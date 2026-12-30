package in.daymove.app;

import android.content.res.AssetManager;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.tensorflow.lite.Interpreter;

final class PoseEngine implements AutoCloseable {
    private static final int SIZE=192;
    private final Interpreter interpreter;
    private final ByteBuffer input=ByteBuffer.allocateDirect(SIZE*SIZE*3).order(ByteOrder.nativeOrder());
    private final float[][][][] pose=new float[1][1][17][3];

    PoseEngine(AssetManager assets) throws IOException {
        ByteBuffer model;
        try (InputStream in=assets.open("movenet.tflite")) {
            model=ByteBuffer.allocateDirect(in.available()).order(ByteOrder.nativeOrder());
            byte[] bytes=new byte[65536];
            int size;
            while ((size=in.read(bytes))>0) model.put(bytes,0,size);
            model.rewind();
        }
        interpreter=new Interpreter(model,new Interpreter.Options().setNumThreads(2));
    }

    // NV21 to RGB with sensor rotation and letterboxing. No frames leave the preview process.
    float[][] read(byte[] nv21,int width,int height,int rotation) {
        input.clear();
        boolean swap=rotation==90 || rotation==270;
        int outWidth=swap?height:width;
        int outHeight=swap?width:height;
        int square=Math.max(width,height);
        for (int row=0;row<SIZE;row++) {
            int y=row*square/SIZE-(square-outHeight)/2;
            for (int col=0;col<SIZE;col++) {
                int x=col*square/SIZE-(square-outWidth)/2;
                if (x<0 || x>=outWidth || y<0 || y>=outHeight) {
                    input.put((byte)0).put((byte)0).put((byte)0);
                    continue;
                }
                int sx=x, sy=y;
                switch (rotation) {
                    case 90: sx=y; sy=height-1-x; break;
                    case 180: sx=width-1-x; sy=height-1-y; break;
                    case 270: sx=width-1-y; sy=x; break;
                }
                int uv=width*height+(sy/2)*width+(sx&~1);
                int luma=Math.max(0,(nv21[sy*width+sx]&255)-16)*298;
                int v=(nv21[uv]&255)-128, u=(nv21[uv+1]&255)-128;
                input.put(channel(luma+409*v)).put(channel(luma-100*u-208*v)).put(channel(luma+516*u));
            }
        }
        input.rewind();
        interpreter.run(input,pose);
        return pose[0][0];
    }
    private static byte channel(int n) { return (byte)Math.max(0,Math.min(255,(n+128)>>8)); }
    @Override public void close() { interpreter.close(); }
}
