package in.daymove.app;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Grants the camera temporary access to one randomly named capture in the app cache. */
public final class PhotoProvider extends ContentProvider {
    static final String AUTHORITY="in.daymove.app.meals";
    static Uri uri(String token) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(token+".jpg").build();
    }
    static File file(Context context,Uri uri) {
        String name=uri.getLastPathSegment();
        if (!AUTHORITY.equals(uri.getAuthority()) || uri.getPathSegments().size()!=1
                || name==null || !name.matches("[0-9a-f-]{36}\\.jpg"))
            throw new IllegalArgumentException("Invalid capture URI");
        return new File(context.getCacheDir(),name);
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "image/jpeg"; }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        File f=file(getContext(),uri);
        if (!f.isFile()) throw new FileNotFoundException("Capture expired");
        int flags=ParcelFileDescriptor.parseMode(mode) & ~ParcelFileDescriptor.MODE_CREATE;
        return ParcelFileDescriptor.open(f,flags);
    }
    @Override public Cursor query(Uri uri,String[] cols,String selection,String[] args,String order) {
        File f=file(getContext(),uri);
        if (cols==null) cols=new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(cols);
        MatrixCursor.RowBuilder row=cursor.newRow();
        for (String col:cols) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) row.add(f.getName());
            else if (OpenableColumns.SIZE.equals(col)) row.add(f.length());
            else row.add(null);
        }
        return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues v,String selection,String[] args) { throw new UnsupportedOperationException(); }
}
