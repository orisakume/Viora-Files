package com.viora.files;

import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.view.animation.*;
import android.widget.CompoundButton;
import android.widget.Switch;

final class SquashToggle extends CompoundButton {
    private final MainActivity a;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float position,stretch;
    private ValueAnimator travel,press;
    private Runnable settled;
    boolean motionControl;
    private boolean animateThumb(){return ValueAnimator.areAnimatorsEnabled()&&(motionControl||a.motion);}

    SquashToggle(MainActivity activity,boolean initial){
        super(activity);
        a=activity;
        setBackground(null);
        setButtonDrawable((android.graphics.drawable.Drawable)null);
        setClickable(true);setFocusable(true);
        super.setChecked(initial);position=initial?1:0;
    }
    @Override public CharSequence getAccessibilityClassName(){return Switch.class.getName();}
    private void squeeze(float target){
        if(press!=null)press.cancel();
        press=ValueAnimator.ofFloat(stretch,target);
        press.setDuration(115);
        press.addUpdateListener(v->{stretch=(float)v.getAnimatedValue();invalidate();});
        press.start();
    }
    @Override public void setPressed(boolean down){
        super.setPressed(down);
        if(a!=null&&animateThumb()&&(travel==null||!travel.isRunning()))squeeze(down?.65f:0);
    }
    void onSettled(Runnable r){settled=r;}
    @Override public void setChecked(boolean checked){
        if(a==null){super.setChecked(checked);return;}
        if(checked==isChecked())return;
        boolean animate=animateThumb();
        if(travel!=null){travel.removeAllListeners();travel.cancel();}
        if(press!=null)press.cancel();
        super.setChecked(checked);
        float end=checked?1:0,start=position,initial=stretch;
        if(!animate){position=end;stretch=0;invalidate();if(settled!=null)settled.run();return;}
        travel=ValueAnimator.ofFloat(0,1);
        travel.setDuration(385);travel.setInterpolator(new LinearInterpolator());
        travel.addUpdateListener(v->{
            float t=(float)v.getAnimatedValue();
            float glide=MotionUi.smooth((t-.08f)/.66f);
            float bounce=(float)Math.sin(Math.PI*MotionUi.clamp((t-.65f)/.35f));
            position=start+(end-start)*(glide+.055f*bounce);
            stretch=initial*(1-MotionUi.smooth(t/.35f))+(float)Math.sin(Math.PI*MotionUi.clamp(t/.72f))-.32f*bounce;
            invalidate();
        });
        travel.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator animation){if(settled!=null&&isAttachedToWindow())settled.run();}
        });
        travel.start();
    }
    @Override protected void onDraw(Canvas c){
        float cy=getHeight()/2f,w=getWidth(),r=a.dp(15);
        float t=MotionUi.clamp(position);
        ink.setColor((int)new ArgbEvaluator().evaluate(t,a.dark?0xff55515e:0xffccc6d6,a.purple));
        c.drawRoundRect(0,cy-r,w,cy+r,r,r,ink);
        float rx=a.dp(11)*(1+.39f*stretch),ry=a.dp(11)*(1-.16f*stretch);
        float x=Math.max(rx+a.dp(2),Math.min(w-rx-a.dp(2),r+position*(w-2*r)));
        ink.setColor(a.dark&&t>.5f?0xff2d1744:Color.WHITE);
        c.drawRoundRect(x-rx,cy-ry,x+rx,cy+ry,ry,ry,ink);
    }
}
