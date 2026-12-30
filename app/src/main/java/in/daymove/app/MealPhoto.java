package in.daymove.app;

import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.tensorflow.lite.Interpreter;

final class MealPhoto {
    static Bitmap read(Context context,Uri uri) throws IOException {
        ContentResolver resolver=context.getContentResolver();
        if (Build.VERSION.SDK_INT>=28) {
            try {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,source)->{
                    int w=info.getSize().getWidth(), h=info.getSize().getHeight();
                    float scale=Math.min(1f,800f/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            } catch (IOException | IllegalArgumentException unsupported) {
                // A provider may still yield a readable stream when descriptor decoding fails.
            }
        }
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try (InputStream in=resolver.openInputStream(uri)) { BitmapFactory.decodeStream(in,null,opts); }
        if (opts.outWidth<1 || opts.outHeight<1) throw new IOException("Unreadable image");
        opts.inSampleSize=1;
        while (Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1000) opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;
        Bitmap source;
        try (InputStream in=resolver.openInputStream(uri)) { source=BitmapFactory.decodeStream(in,null,opts); }
        if (source==null) throw new IOException("Unreadable image");
        Matrix transform=new Matrix();
        try (InputStream in=resolver.openInputStream(uri)) {
            ExifInterface exif=new ExifInterface(in);
            int orientation=exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            switch (orientation) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: transform.setScale(-1,1); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: transform.setScale(1,-1); break;
                case ExifInterface.ORIENTATION_ROTATE_90: transform.setRotate(90); break;
                case ExifInterface.ORIENTATION_ROTATE_180: transform.setRotate(180); break;
                case ExifInterface.ORIENTATION_ROTATE_270: transform.setRotate(270); break;
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    transform.setRotate(90);
                    transform.postScale(-1,1);
                    break;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    transform.setRotate(-90);
                    transform.postScale(-1,1);
                    break;
            }
        } catch (IOException ignored) { return source; }
        return Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),transform,true);
    }
    static byte[] compress(Bitmap image) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        if (!image.compress(Bitmap.CompressFormat.JPEG,85,out)) throw new IOException("Image conversion failed");
        return out.toByteArray();
    }
    static byte[] pixels(Bitmap image) {
        return pixels(image,192);
    }
    static byte[] pixels(Bitmap image,int size) {
        Bitmap small=Bitmap.createScaledBitmap(image,size,size,true);
        int[] colors=new int[size*size];
        small.getPixels(colors,0,size,0,0,size,size);
        byte[] input=new byte[colors.length*3];
        int i=0;
        for (int rgb:colors) {
            input[i++]=(byte)(rgb>>16);
            input[i++]=(byte)(rgb>>8);
            input[i++]=(byte)rgb;
        }
        return input;
    }
    static final class Scores {
        final List<String> labels;
        final byte[] values;
        final int best,margin;
        Scores(List<String> labels,byte[] values) {
            if (labels.size()!=values.length || labels.isEmpty()) throw new IllegalArgumentException("Invalid labels");
            this.labels=labels;
            this.values=values;
            int index=0,second=0;
            for (int i=1;i<values.length;i++) {
                int value=values[i]&255;
                if (value>(values[index]&255)) {
                    second=values[index]&255;
                    index=i;
                } else second=Math.max(second,value);
            }
            best=index;
            margin=(values[index]&255)-second;
        }
        String label() { return labels.get(best).trim(); }
        int strength() { return values[best]&255; }
    }
    static final class Result {
        final List<String> names=new ArrayList<>();
        Foods.Portion portion;
        String label="";
        void select(String name,Foods catalog) {
            if (catalog==null) return;
            portion=catalog.estimate(name);
            if (portion!=null) label=name;
        }
    }
    private static Scores run(AssetManager assets,Bitmap photo,String name,int size) throws IOException {
        List<String> labels=new ArrayList<>();
        try (BufferedReader reader=new BufferedReader(new InputStreamReader(
                assets.open(name+"-labels.txt"),StandardCharsets.UTF_8))) {
            String line;
            while ((line=reader.readLine())!=null) labels.add(line);
        }
        byte[][] scores=new byte[1][labels.size()];
        try (AssetFileDescriptor fd=assets.openFd(name+".tflite");
             FileInputStream input=new FileInputStream(fd.getFileDescriptor())) {
            MappedByteBuffer model=input.getChannel().map(FileChannel.MapMode.READ_ONLY,fd.getStartOffset(),fd.getLength());
            try (Interpreter classifier=new Interpreter(model,new Interpreter.Options().setNumThreads(2))) {
                ByteBuffer buffer=ByteBuffer.allocateDirect(size*size*3).order(ByteOrder.nativeOrder());
                buffer.put(pixels(photo,size));
                buffer.rewind();
                classifier.run(buffer,scores);
            }
        }
        return new Scores(labels,scores[0]);
    }
    static Result classify(AssetManager assets,Bitmap photo,Foods catalog) throws IOException {
        Scores dishes=null, general=null;
        try { dishes=run(assets,photo,"food",192); }
        catch (IOException | RuntimeException | LinkageError unavailable) { /* Try the independent model. */ }
        try { general=run(assets,photo,"produce",224); }
        catch (IOException | RuntimeException | LinkageError unavailable) {
            if (dishes==null) throw new IOException("No image classifier available");
        }
        return combine(dishes,general,catalog);
    }
    static Result combine(Scores dishes,Scores general,Foods catalog) {
        Result result=new Result();
        // Both models use unsigned scores scaled by 1/256. A runner-up is an alternative,
        // never a second dish. Avoid a forced match for ambiguous and non-food images.
        boolean food=general!=null && general.best>=924 && general.best<=969 && general.best!=958;
        boolean clear=general!=null && general.strength()>=96 && general.margin>=32;
        if (clear && !food && general.strength()>=160 && general.best!=923) return result;
        if (clear && food) {
            result.select(general.label(),catalog);
            if (result.portion!=null) {
                result.names.add(general.label());
                return result;
            }
        }
        if (dishes!=null) {
            result.names.addAll(suggestions(dishes.labels,dishes.values));
            if (dishes.best>0 && dishes.strength()>=64 && dishes.margin>=20 &&
                    !result.names.isEmpty() && result.names.get(0).equals(dishes.label())) {
                result.select(dishes.label(),catalog);
            }
        }
        if (food && general.strength()>=40 && catalog!=null && catalog.estimate(general.label())!=null
                && !result.names.contains(general.label())) result.names.add(0,general.label());
        if (result.names.size()>3) result.names.remove(3);
        return result;
    }
    static List<String> suggestions(List<String> labels,byte[] scores) {
        List<Integer> ranked=new ArrayList<>();
        // The first output is background. Scores are unsigned bytes with a 1/256 scale.
        for (int i=1;i<scores.length;i++) {
            String label=labels.get(i).trim();
            if (!label.isEmpty() && !label.startsWith("/") && (scores[i]&255)>=10) ranked.add(i);
        }
        ranked.sort((a,b)->Integer.compare(scores[b]&255,scores[a]&255));
        List<String> result=new ArrayList<>();
        if (ranked.isEmpty() || (scores[ranked.get(0)]&255)<26 ||
                (scores[0]&255)>=(scores[ranked.get(0)]&255)) return result;
        for (int i:ranked) {
            result.add(labels.get(i));
            if (result.size()>=3) break;
        }
        return result;
    }
}
