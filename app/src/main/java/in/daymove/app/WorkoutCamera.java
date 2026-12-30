package in.daymove.app;

import android.app.Activity;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.TextureView;
import java.io.IOException;
import java.util.List;

@SuppressWarnings("deprecation")
final class WorkoutCamera implements TextureView.SurfaceTextureListener, AutoCloseable {
    interface Events {
        void onCount(int generation,boolean rep,boolean visible);
        void onState(String status);
    }
    private final TextureView view;
    private final Events events;
    private final HandlerThread worker=new HandlerThread("Workout sensor");
    private final Handler queue;
    private Camera camera;
    private PoseEngine engine;
    private RepCounter counter;
    private volatile boolean closed;
    private boolean failed;
    private int generation;
    private int sensorRotation;
    private long previous;
    private final int displayRotation;

    WorkoutCamera(Activity owner,TextureView view, Events events) {
        this.view=view;
        this.events=events;
        displayRotation=owner.getWindowManager().getDefaultDisplay().getRotation()*90;
        worker.start();
        queue=new Handler(worker.getLooper());
        view.setSurfaceTextureListener(this);
        if (view.isAvailable()) onSurfaceTextureAvailable(view.getSurfaceTexture(),view.getWidth(),view.getHeight());
    }

    void track(Plan.Motion motion,int token) {
        queue.post(()->{
            generation=token;
            counter=null;
            if (motion==Plan.Motion.MANUAL || failed || closed) return;
            try {
                if (engine==null) engine=new PoseEngine(view.getContext().getAssets());
                counter=new RepCounter(motion);
            } catch (IOException | RuntimeException | LinkageError error) {
                failed=true;
                state("Manual counting · Pose model unavailable");
            }
        });
    }

    private void state(String message) {
        view.post(()->{ if (!closed) events.onState(message); });
    }

    private void open(SurfaceTexture surface) {
        if (closed || camera!=null) return;
        try {
            Camera.CameraInfo info=new Camera.CameraInfo();
            int id=0;
            for (int i=0;i<Camera.getNumberOfCameras();i++) {
                Camera.getCameraInfo(i,info);
                if (info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT) { id=i; break; }
            }
            Camera.getCameraInfo(id,info);
            boolean front=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT;
            sensorRotation=front ? (info.orientation+displayRotation)%360 :
                    (info.orientation-displayRotation+360)%360;
            camera=Camera.open(id);
            camera.setDisplayOrientation(front?(360-sensorRotation)%360:sensorRotation);
            Camera.Parameters params=camera.getParameters();
            Camera.Size size=chooseSize(params.getSupportedPreviewSizes());
            params.setPreviewSize(size.width,size.height);
            params.setPreviewFormat(ImageFormat.NV21);
            camera.setParameters(params);
            camera.setPreviewTexture(surface);
            camera.setErrorCallback((code,source)->{
                release();
                state("Camera interrupted · Use manual controls");
            });
            camera.setPreviewCallbackWithBuffer((image,source)->{
                if (closed || source!=camera || image==null) return;
                long now=SystemClock.elapsedRealtime();
                if (counter!=null && now-previous>=75) {
                    previous=now;
                    try {
                        boolean counted=counter.accept(engine.read(image,size.width,size.height,sensorRotation),now);
                        boolean visible=counter.tracking(now);
                        int token=generation;
                        view.post(()->{ if (!closed) events.onCount(token,counted,visible); });
                    } catch (RuntimeException | LinkageError e) {
                        failed=true;
                        counter=null;
                        state("Manual counting · Pose model unavailable");
                    }
                }
                if (!closed && source==camera) source.addCallbackBuffer(image);
            });
            camera.addCallbackBuffer(new byte[size.width*size.height*3/2]);
            camera.startPreview();
            state("Camera ready");
        } catch (IOException | RuntimeException e) {
            release();
            state("Camera unavailable · Use manual controls");
        }
    }

    private static Camera.Size chooseSize(List<Camera.Size> sizes) {
        Camera.Size selected=sizes.get(0);
        int score=Integer.MAX_VALUE;
        for (Camera.Size s:sizes) {
            int delta=Math.abs(s.width-640)+Math.abs(s.height-480);
            if (delta<score) { selected=s;score=delta; }
        }
        return selected;
    }
    private void release() {
        if (camera==null) return;
        Camera old=camera;
        camera=null;
        try { old.setPreviewCallbackWithBuffer(null); old.stopPreview(); }
        catch (RuntimeException ignored) { /* The camera may already be disconnected. */ }
        finally { old.release(); }
    }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int w,int h) {
        queue.post(()->open(surface));
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        if (closed) return true;
        queue.post(()->{ release(); surface.release(); });
        return false;
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
    @Override public void close() {
        if (closed) return;
        closed=true;
        view.setSurfaceTextureListener(null);
        queue.post(()->{
            release();
            if (engine!=null) engine.close();
            worker.quitSafely();
        });
    }
}
