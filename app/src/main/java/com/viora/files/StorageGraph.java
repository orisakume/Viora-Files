package com.viora.files;
import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class StorageGraph extends View {
    final MainActivity a;
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    final long total,used,indexed;
    final long[] sizes;
    float fraction=1f;
    final int[] colors;
    StorageGraph(MainActivity a,long[] bytes){
        super(a);this.a=a;sizes=bytes;colors=a.typeColors;
        total=a.capacity();used=StorageUnits.used(total,a.storage.getUsableSpace());
        long sum=0;for(long size:bytes)sum+=size;indexed=sum;
        setContentDescription(a.capacityText(used)+" used of "+a.capacityText(total));
        setBackground(a.box(a.dark?0xff191525:0xfff2edff,28,true));setClipToOutline(true);
        if(a.ui.enabled()){
            ValueAnimator anim=ValueAnimator.ofFloat(0,1);anim.setDuration(930);anim.setInterpolator(new android.view.animation.DecelerateInterpolator(2));
            anim.addUpdateListener(v->{fraction=(float)v.getAnimatedValue();invalidate();});anim.start();
        }
    }
    void caption(Canvas c,String text,float x,float y,float size,int color,boolean strong){
        brush.setStyle(Paint.Style.FILL);brush.setColor(color);brush.setTypeface(strong?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        brush.setTextAlign(Paint.Align.CENTER);brush.setTextSize(a.dp(size));c.drawText(text,x,y,brush);
    }
    protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),cx=w/2,cy=h*.405f,r=Math.min(w*.31f,h*.312f);
        brush.setShader(new RadialGradient(cx,cy,r*1.7f,a.dark?0xff31204b:0xffe5d8ff,a.dark?0xff121117:0xfff8f5ff,Shader.TileMode.CLAMP));
        brush.setStyle(Paint.Style.FILL);c.drawRect(0,0,w,h,brush);brush.setShader(null);
        brush.setColor(a.dark?0x35c0adff:0x264b2a80);
        for(float x=a.dp(12);x<w;x+=a.dp(14))for(float y=a.dp(12);y<h*.79f;y+=a.dp(14))
            if(Math.hypot(x-cx,y-cy)>r+a.dp(10))c.drawCircle(x,y,a.dp(.75f),brush);
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);
        RectF track=new RectF(cx-r,cy-r,cx+r,cy+r);float start=138,angle=264;
        brush.setStrokeWidth(a.dp(11));brush.setColor(a.dark?0xff423955:0xffded6f0);c.drawArc(track,start,angle,false,brush);
        float progress=(float)StorageUnits.fraction(used,total);
        SweepGradient glow=new SweepGradient(cx,cy,new int[]{0xff8061ff,0xffad66ff,0xff467ff7,0xff37c1d0,0xff8061ff},null);
        Matrix turn=new Matrix();turn.setRotate(start,cx,cy);glow.setLocalMatrix(turn);
        brush.setShader(glow);c.drawArc(track,start,angle*progress*fraction,false,brush);brush.setShader(null);
        for(int i=0;i<=40;i++){
            double theta=Math.toRadians(start+angle*i/40);float x=(float)Math.cos(theta),y=(float)Math.sin(theta);
            float b=r-a.dp(12),e=b-a.dp(i%5==0?6:2);
            brush.setColor(i<=40*progress*fraction?a.purple:a.sub);brush.setAlpha(i<=40*progress*fraction?200:70);
            brush.setStrokeWidth(a.dp(1));c.drawLine(cx+b*x,cy+b*y,cx+e*x,cy+e*y,brush);
        }
        caption(c,Math.round(progress*fraction*100)+"%",cx,cy+a.dp(7),34,a.fg,true);
        caption(c,"STORAGE USED",cx,cy+a.dp(26),10,a.sub,true);
        caption(c,a.capacityText(used)+" of "+a.capacityText(total),cx,cy+r-a.dp(1),14,a.fg,true);
        caption(c,a.capacityText(total-used)+" available",cx,cy+r+a.dp(18),12,a.sub,false);
        float x=a.dp(18),width=w-2*x;
        for(int i=0;i<sizes.length;i++)if(sizes[i]>0){
            float end=x+width*(float)StorageUnits.fraction(sizes[i],indexed)*fraction;
            brush.setColor(colors[i]);if(end-x>2)c.drawRoundRect(x,h-a.dp(23),end-2,h-a.dp(14),a.dp(3),a.dp(3),brush);x=end;
        }
    }
    static void add(Viora v,Viora.Panel panel,long[] bytes){
        MainActivity a=v.a;StorageGraph graph=new StorageGraph(a,bytes);
        panel.body.addView(graph,new LinearLayout.LayoutParams(-1,v.dp(263)));
        a.gap(panel.body,18);panel.body.addView(a.label("Indexed files",19));
        panel.note(a.size(graph.indexed)+" · excludes system and private app storage");
        LinearLayout group=a.vertical();group.setBackground(a.box(a.surface,22,true));a.pad(group,14,6);
        for(int i=0;i<bytes.length;i++){
            int n=i;LinearLayout row=a.horizontal();a.pad(row,0,10);
            View icon=n<6?a.new FileTypeIcon(n):a.new Glyph("apps",a.purple);
            row.addView(icon,new LinearLayout.LayoutParams(v.dp(25),v.dp(28)));
            LinearLayout text=a.vertical();a.pad(text,12,0);
            text.addView(a.label(a.types[n],14));a.gap(text,6);
            ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(a.typeColors[n]));
            bar.setMax(1000);bar.setProgress((int)(1000.0*StorageUnits.fraction(bytes[n],graph.indexed)),a.ui.enabled());
            text.addView(bar,new LinearLayout.LayoutParams(-1,v.dp(5)));row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(a.text(a.size(bytes[n]),13,a.fg,true));row.setOnClickListener(view->{panel.close();a.navigate(a.types[n]);});
            a.ui.press(row,"storage");group.addView(row);
        }
        panel.body.addView(group);a.gap(panel.body,12);
    }
}
