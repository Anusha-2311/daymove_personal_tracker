package in.daymove.app;

import static java.lang.Math.abs;
import static java.lang.Math.atan2;
import static java.lang.Math.min;
import static java.lang.Math.toDegrees;

/** Converts reliable MoveNet landmarks into complete movement cycles, one exercise at a time. */
final class RepCounter {
    private final Plan.Motion motion;
    private enum Position { START, EXTREME, BETWEEN, LOST }
    private Position last = Position.LOST;
    private boolean ready, reached;
    private int stable;
    private long lastVisible, lastCount;

    RepCounter(Plan.Motion motion) { this.motion=motion; }

    boolean accept(float[][] pose,long millis) {
        Position position=position(pose);
        if (position==Position.LOST) {
            if (millis-lastVisible>800) { ready=false; reached=false; }
            stable=0;
            return false;
        }
        lastVisible=millis;
        stable = last==position ? stable+1 : 1;
        last=position;
        if (stable!=2) return false;
        if (motion==Plan.Motion.BICYCLE) {
            // Each alternating knee drive counts once. Either side may lead.
            if (position==Position.BETWEEN) return false;
            boolean rightKnee = position==Position.EXTREME;
            if (ready && reached==rightKnee) return false;
            ready=true;
            reached=rightKnee;
            if (millis-lastCount<230) return false;
            lastCount=millis;
            return true;
        }
        if (position==Position.EXTREME && ready) reached=true;
        if (position!=Position.START) return false;
        ready=true;
        if (!reached) return false;
        reached=false;
        if (millis-lastCount<400) return false;
        lastCount=millis;
        return true;
    }

    boolean tracking(long millis) { return lastVisible>0 && millis-lastVisible<600; }

    // Keypoints use [y, x, confidence] in a square input. Both sides share the same scale.
    private Position position(float[][] p) {
        switch (motion) {
            case SQUAT: case LUNGE:
                return flex(p,11,13,15,151,119);
            case PRESS: case DIP:
                return flex(p,5,7,9,148,112);
            case HINGE:
                return flex(p,5,11,13,148,120);
            case SIDE_RAISE:
                if (score(p,13,11,12)<.29 || p[14][2]<.29) return Position.LOST;
                double left=atan2(p[13][0]-p[11][0],p[13][1]-p[11][1]);
                double right=atan2(p[14][0]-p[12][0],p[14][1]-p[12][1]);
                return range(toDegrees(abs(left-right)),15,32);
            case BRIDGE:
                return range(bestAngle(p,5,11,13),143,157);
            case LEG_RAISE:
                return flex(p,5,11,15,146,116);
            case CRUNCH:
                return flex(p,5,11,13,130,110);
            case BURPEE:
                // Upright, horizontal plank, upright. Require the full body in frame.
                if (score(p,5,11,15)<.29 && score(p,6,12,16)<.29) return Position.LOST;
                int side=score(p,5,11,15)>score(p,6,12,16)?0:1;
                float span=p[15+side][0]-p[5+side][0];
                float width=abs(p[15+side][1]-p[5+side][1]);
                if (span>.25 && span>2*width) return Position.START;
                if (width>.24 && abs(span)<width*.34) return Position.EXTREME;
                return Position.BETWEEN;
            case BICYCLE:
                if (score(p,11,13,15)<.29 || score(p,12,14,16)<.29) return Position.LOST;
                double leftKnee=angle(p[11],p[13],p[15]);
                double rightKnee=angle(p[12],p[14],p[16]);
                if (leftKnee<105 && rightKnee>135) return Position.START;
                if (rightKnee<105 && leftKnee>135) return Position.EXTREME;
                return Position.BETWEEN;
            default:
                return Position.LOST;
        }
    }

    private static Position range(double value,double start,double extreme) {
        if (!Double.isFinite(value)) return Position.LOST;
        if (value<=start) return Position.START;
        if (value>=extreme) return Position.EXTREME;
        return Position.BETWEEN;
    }
    private static Position flex(float[][] p,int a,int b,int c,int start,int extreme) {
        double left=score(p,a,b,c), right=score(p,a+1,b+1,c+1);
        double value=bestAngle(p,a,b,c);
        if (left>.43 && right>.43) {
            value=min(angle(p[a],p[b],p[c]),angle(p[a+1],p[b+1],p[c+1]));
        }
        return range(-value,-start,-extreme);
    }
    private static float score(float[][] p,int a,int b,int c) {
        return min(p[a][2], min(p[b][2],p[c][2]));
    }
    private static double bestAngle(float[][] p,int a,int b,int c) {
        float left=score(p,a,b,c), right=score(p,a+1,b+1,c+1);
        if (left<.29 && right<.29) return Double.NaN;
        int side=left>=right?0:1;
        return angle(p[a+side],p[b+side],p[c+side]);
    }
    private static double angle(float[] a,float[] b,float[] c) {
        float ax=a[1]-b[1], ay=a[0]-b[0], cx=c[1]-b[1], cy=c[0]-b[0];
        if (ax*ax+ay*ay<.0006 || cx*cx+cy*cy<.0006) return Double.NaN;
        return toDegrees(atan2(abs(ax*cy-ay*cx),ax*cx+ay*cy));
    }
}
