package in.daymove.app;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.text.NumberFormat;
import java.util.Locale;

final class Ui {
    static final int PAPER=0xFFFAF9FD, WHITE=0xFFFFFFFF, INK=0xFF231E36, MUTED=0xFF6C667E,
            PURPLE=0xFF6040CA, PALE=0xFFEFEAFF, RULE=0xFFEAE7F1, GREEN=0xFF166353;
    static final int FILL=-1, WRAP=-2;
    final Activity owner;
    final Typeface regular, bold;
    private final float scale;

    Ui(Activity owner) {
        this.owner=owner;
        scale=owner.getResources().getDisplayMetrics().density;
        regular=Typeface.createFromAsset(owner.getAssets(),"DMSans_400Regular.ttf");
        bold=Typeface.createFromAsset(owner.getAssets(),"DMSans_700Bold.ttf");
    }
    int dp(int count) { return count<=0 ? count : Math.round(scale*count); }
    void pad(View view,int left,int top,int right,int bottom) {
        view.setPadding(dp(left),dp(top),dp(right),dp(bottom));
    }
    LinearLayout column() {
        LinearLayout layout=new LinearLayout(owner);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    LinearLayout row() {
        LinearLayout layout=new LinearLayout(owner);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    LinearLayout root() {
        LinearLayout layout=column();
        layout.setBackgroundColor(PAPER);
        if (Build.VERSION.SDK_INT>=30) {
            owner.getWindow().setDecorFitsSystemWindows(false);
            layout.setOnApplyWindowInsetsListener((v,insets)->{
                Insets bars=insets.getInsets(WindowInsets.Type.systemBars()
                        |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                return insets;
            });
        }
        return layout;
    }
    void put(LinearLayout parent,View child,int width,int height,float weight) {
        parent.addView(child,new LinearLayout.LayoutParams(dp(width),dp(height),weight));
    }
    void add(LinearLayout parent,View child) { put(parent,child,FILL,WRAP,0); }
    void gap(LinearLayout parent,int height) { put(parent,new Space(owner),FILL,height,0); }
    void space(LinearLayout parent,int width) { put(parent,new Space(owner),width,1,0); }
    void line(LinearLayout parent) {
        View divider=new View(owner);
        divider.setBackgroundColor(RULE);
        parent.addView(divider,new LinearLayout.LayoutParams(FILL,1));
    }
    TextView text(String copy,int size,int color,boolean strong) {
        TextView label=new TextView(owner);
        label.setText(copy);
        label.setTextColor(color);
        label.setTypeface(strong?bold:regular);
        label.setTextSize(size);
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        if (size>=23) label.setLetterSpacing(-0.028f);
        return label;
    }
    GradientDrawable box(int color,int radius) {
        GradientDrawable background=new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }
    void press(View target,int color,int radius,Runnable action) {
        target.setBackground(new RippleDrawable(ColorStateList.valueOf(0x246040CA),box(color,radius),box(WHITE,radius)));
        target.setFocusable(true);
        target.setOnClickListener(v->action.run());
    }
    TextView button(String title,boolean primary,Runnable action) {
        TextView button=text(title,15,primary?WHITE:PURPLE,true);
        button.setGravity(Gravity.CENTER);
        pad(button,10,12,10,12);
        button.setMinHeight(dp(48));
        press(button,primary?PURPLE:PALE,16,action);
        button.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(Button.class.getName());
            }
        });
        return button;
    }
    LinearLayout sheet() {
        LinearLayout view=column();
        pad(view,22,12,22,10);
        return view;
    }
    static String digits(int n) { return NumberFormat.getIntegerInstance(Locale.US).format(n); }
    static String clock(long ms) {
        long seconds=ms/1000;
        return String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60);
    }
    static String energy(Session session) {
        return session.weight>0 ? "  ·  ~"+Math.round(session.activeKcal())+" kcal" : "";
    }
    final class Ring extends View {
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.drawable.Drawable feet;
        private int total;
        Ring(int total) {
            super(owner);
            this.total=total;
            feet=owner.getDrawable(R.drawable.steps).mutate();
            feet.setTint(PURPLE);
        }
        void update(int n) { total=n; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            float c=getWidth()/2f;
            float r=c-dp(4);
            brush.setStrokeWidth(dp(6));
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeCap(Paint.Cap.ROUND);
            brush.setColor(0xFFEDE8FC);
            canvas.drawCircle(c,c,r,brush);
            brush.setColor(PURPLE);
            canvas.drawArc(c-r,c-r,c+r,c+r,-90,360f*Math.min(1,total/(float)Plan.GOAL),false,brush);
            int mid=(int)c, s=dp(13);
            feet.setBounds(mid-s,mid-s,mid+s,mid+s);
            feet.draw(canvas);
        }
    }
    View icon(int item,int color) {
        return new View(owner) {
            @Override protected void onDraw(Canvas canvas) {
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(1.85f);
                canvas.scale(getWidth()/24f,getHeight()/24f);
                if (item==0) {
                    canvas.drawRoundRect(3,5,21,21,4,4,p);
                    canvas.drawLine(3,10,21,10,p);
                    canvas.drawLine(8,3,8,7,p);
                    canvas.drawLine(16,3,16,7,p);
                    canvas.drawLine(9,15,11,17,p);
                    canvas.drawLine(11,17,15,13,p);
                } else if (item==1) {
                    canvas.drawRoundRect(4,3,20,21,3,3,p);
                    canvas.drawLine(8,3,8,21,p);
                    canvas.drawLine(11,9,16,9,p);
                    canvas.drawLine(11,13,15,13,p);
                } else if (item==3) {
                    canvas.drawLine(4,3,4,8,p);
                    canvas.drawLine(7,3,7,8,p);
                    canvas.drawLine(10,3,10,8,p);
                    canvas.drawArc(4,5,10,11,0,180,false,p);
                    canvas.drawLine(7,11,7,21,p);
                    Path knife=new Path();
                    knife.moveTo(18,21);
                    knife.lineTo(18,3);
                    knife.quadTo(14,5,14,14);
                    knife.lineTo(18,14);
                    canvas.drawPath(knife,p);
                } else {
                    for (int row=0;row<3;row++) {
                        int y=5+7*row, x=row==1?15:8;
                        canvas.drawLine(3,y,x-2,y,p);
                        canvas.drawLine(x+2,y,21,y,p);
                        canvas.drawCircle(x,y,2.25f,p);
                    }
                }
            }
        };
    }
}
