package in.daymove.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;

final class PlanArt {
    // Source rectangles in the seven original screenshots.
    private static final int[][][] REGIONS = {
        {{38,198,213,390},{250,241,473,390},{544,198,718,390},{42,444,195,625},
         {212,500,485,616},{495,499,750,614},{44,694,320,808},{385,686,730,809}},
        {{25,183,202,382},{222,197,475,382},{542,182,746,382},{14,448,271,601},
         {318,438,454,601},{493,483,764,602},{54,679,395,820},{440,658,695,823}},
        {{15,240,255,375},{281,195,493,377},{501,262,769,368},{25,451,240,598},
         {270,456,491,599},{505,430,762,598},{27,667,411,806},{445,683,744,805}},
        {{70,211,200,410},{306,206,474,410},{568,221,719,410},{45,468,215,636},
         {257,518,480,635},{500,464,758,634},{39,704,359,832},{407,712,724,832}},
        {{26,206,203,392},{267,206,455,392},{496,265,763,379},{54,450,204,618},
         {300,450,440,619},{488,469,750,619},{36,694,354,820},{414,682,732,821}},
        {{38,218,302,405},{327,218,489,405},{590,218,704,405},{55,467,171,651},
         {253,462,470,651},{505,537,735,651},{70,715,366,834},{417,720,681,835}},
        {{62,197,178,403},{315,197,453,403},{565,232,724,403},{42,451,161,629},
         {261,484,460,626},{490,500,766,619},{81,738,337,823},{447,678,611,823}}
    };
    private final Context context;
    private Bitmap bitmap;
    private int day=-1;
    PlanArt(Context context) { this.context=context; }
    Bitmap page(int selected) {
        if (day!=selected) {
            try (InputStream stream=context.getAssets().open("day"+selected+".webp")) {
                bitmap=BitmapFactory.decodeStream(stream);
                day=selected;
            } catch (IOException e) { throw new IllegalStateException(e); }
        }
        return bitmap;
    }
    int background(int day) { return page(day).getPixel(12,155); }
    View image(int selected,int move) {
        Bitmap source=page(selected);
        int[] region=REGIONS[selected][move];
        Rect from=new Rect(region[0],region[1],region[2],region[3]);
        View picture=new View(context) {
            final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                float width=getWidth()-getPaddingLeft()-getPaddingRight();
                float height=getHeight()-getPaddingTop()-getPaddingBottom();
                float scale=Math.min(width/from.width(),height/from.height());
                float dx=(width-from.width()*scale)/2f+getPaddingLeft();
                float dy=(height-from.height()*scale)/2f+getPaddingTop();
                canvas.drawBitmap(source,from,new RectF(dx,dy,dx+from.width()*scale,dy+from.height()*scale),brush);
            }
        };
        picture.setContentDescription(Plan.DAYS[selected][move].name+" illustration");
        return picture;
    }
}
