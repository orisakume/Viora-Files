package com.viora.files;

import android.animation.*;
import android.app.Dialog;
import android.graphics.*;
import android.view.*;
import android.view.animation.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import java.util.function.IntConsumer;

final class MotionUi {
    final MainActivity a;
    MotionUi(MainActivity activity) { a=activity; }
    int dp(float n){return a.dp(n);}
    boolean enabled(){return a.motion && ValueAnimator.areAnimatorsEnabled();}
    static float clamp(float x){return Math.max(0,Math.min(1,x));}
    static float smooth(float x){x=clamp(x);return x*x*(3-2*x);}
    void press(View v, String shape){
        v.setOnTouchListener((icon,event)->{
            if(!enabled())return false;
            int action=event.getActionMasked();
            if(action==0 || action==1 || action==3){
                boolean down=action==0;
                if(down){
                    View glyph=icon instanceof ViewGroup&&((ViewGroup)icon).getChildCount()>0?((ViewGroup)icon).getChildAt(0):icon;
                    if(glyph instanceof MainActivity.Glyph)((MainActivity.Glyph)glyph).play();
                }
                float angle="refresh".equals(shape)?-80:"trash".equals(shape)?-10:"settings".equals(shape)?32:"more".equals(shape)?15:"search".equals(shape)?-15:0;
                icon.animate().scaleX(down?.83f:1).scaleY(down?.83f:1)
                    .rotation(down?angle:0).translationY(down && "sort".equals(shape)?dp(3):0)
                    .setDuration(down?85:235).setInterpolator(down?new DecelerateInterpolator():new OvershootInterpolator(1.6f)).start();
            }
            return false;
        });
    }

    // The loading and result screens use different views but share one animation clock.
    class Shortcut extends View {
        final String name;
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        float pulse;
        Shortcut(String key,int color){
            super(a);name=key;ink.setColor(color);ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(1.85f);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
        }
        protected void onDraw(Canvas c){
            float scale=dp(23)/24f;
            c.translate(getWidth()/2f,getHeight()/2f);c.scale(scale,scale);c.translate(-12,-12);
            path.rewind();
            switch(name){
                case "Recents":
                    c.drawCircle(12,12,9,ink);c.drawLine(12,12,16,14,ink);
                    c.rotate(65*pulse,12,12);c.drawLine(12,12,12,6,ink);break;
                case "Downloads":
                    c.drawLine(4,20,20,20,ink);c.translate(0,2*pulse);
                    c.drawLine(12,3,12,15,ink);path.moveTo(7,10);path.lineTo(12,15);path.lineTo(17,10);break;
                case "Photos":
                    c.drawRoundRect(2.5f,3,21.5f,21,4,4,ink);c.drawCircle(8,8,1.4f+pulse,ink);
                    path.moveTo(3,17);path.lineTo(8,13);path.lineTo(11,16);path.lineTo(16,10-pulse);path.lineTo(21,15);break;
                case "Videos":
                    c.drawRoundRect(2,4,22,20,4,4,ink);c.translate(pulse,0);
                    path.moveTo(10,8.5f);path.lineTo(15,12);path.lineTo(10,15.5f);path.close();break;
            }
            c.drawPath(path,ink);
        }
    }
    View shortcut(String key,String symbol,int color){
        if(Arrays.asList(a.tools.shortcuts).contains(key))return a.new Glyph(key,color);
        if(Arrays.asList(a.defaultDock).contains(key))return new Shortcut(key,color);
        if(key.equals("Recently deleted")||key.equals("Delete"))return a.new Glyph("trash",color);
        if(key.equals("Favorites")||key.equals("Large files")||key.equals("Find duplicates")||key.equals("Bluetooth")||key.equals("WhatsApp"))return a.new Glyph(key,color);
        if(key.equals("Copy"))return a.new Glyph("Find duplicates",color);
        if(key.equals("Move"))return a.new Glyph("moveFile",color);
        if(key.equals("Share")||key.equals("Tag")||key.equals("Tags")||key.equals("Home")||key.startsWith("Tag · "))return a.new Glyph(key,color);
        if(key.equals("More"))return a.new Glyph("more",color);
        if(key.equals("Settings"))return a.new Glyph("settings",color);
        if(key.equals("Search"))return a.new Glyph("search",color);
        if(key.equals("Default apps"))return a.new Glyph("apps",color);
        if(key.equals("Customize dock"))return a.new Glyph("grid",color);
        if(key.equals("All files"))return a.new Glyph("list",color);
        if(key.equals("App files"))return a.new Glyph("folder",color);
        if(key.startsWith("/")||key.equals("Internal storage"))return a.new Glyph("folder",color);
        TextView icon=a.text(symbol,23,color,true);icon.setGravity(Gravity.CENTER);return icon;
    }
    float left=-1,right=-1;
    int target=-1;
    ValueAnimator glide;
    Dock visible;
    class Dock extends LinearLayout {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Dock(){super(a);setOrientation(HORIZONTAL);setWillNotDraw(false);}
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int available=MeasureSpec.getSize(widthSpec), count=getChildCount();
            int width=count==1?Math.min(dp(60),available):
                Math.min(available,Math.max(count*dp(72),Math.round(available*(count/4f))));
            super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),heightSpec);
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);
            if(left<0 || visible!=this || getChildCount()==0)return;
            float w=getWidth()/(float)getChildCount(), pad=dp(5), radius=getHeight()/2f-pad;
            float inset=Math.max(0,radius-(right-left)*w/2+pad);
            paint.setColor(a.selectedBg);
            c.drawRoundRect(left*w+pad,pad+inset,right*w-pad,getHeight()-pad-inset,radius,radius,paint);
        }
    }
    LinearLayout createDock(List<String> keys){
        Dock d=new Dock(); visible=d;
        int next=keys.indexOf(a.screen);
        if(a.folder!=null){
            next=keys.indexOf(a.folder.getAbsolutePath());
            if(next<0 && a.folder.equals(a.storage))next=keys.indexOf("Internal storage");
            if(next<0 && a.folder.equals(new java.io.File(a.storage,"Download")))next=keys.indexOf("Downloads");
        }
        if(next==target && enabled())return d;
        if(glide!=null)glide.cancel();
        target=next;
        if(next<0){left=right=-1;return d;}
        final int end=next;
        boolean entering=left<0 || right>keys.size();
        final float l=entering?end+.35f:left,r=entering?end+.65f:right;
        if(!enabled() || keys.size()==1){left=end;right=end+1;return d;}
        boolean forward=end>(l+r-1)*.5f;
        glide=ValueAnimator.ofFloat(0,1);
        glide.setDuration(405);
        glide.setInterpolator(new LinearInterpolator());
        glide.addUpdateListener(anim->{
            float t=(float)anim.getAnimatedValue();
            float lead=smooth(t/.74f), follow=smooth((t-.16f)/.84f);
            float bounce=.047f*(float)Math.sin(Math.PI*clamp((t-.72f)/.28f));
            left=l+(end-l)*(forward?follow:lead)+(forward?bounce:0);
            right=r+(end+1-r)*(forward?lead:follow)-(forward?0:bounce);
            visible.invalidate();
            View slot=visible.getChildAt(end);
            if(slot instanceof LinearLayout){
                View icon=((LinearLayout)slot).getChildAt(0);
                if(icon!=null){
                    float pulse=(float)Math.sin(Math.PI*smooth((t-.25f)/.75f));
                    if(icon instanceof Shortcut){((Shortcut)icon).pulse=pulse;icon.invalidate();}
                    icon.setTranslationY(-dp(3)*pulse);
                    icon.setScaleX(1+.14f*pulse);icon.setScaleY(1+.14f*pulse);
                    icon.setRotation((forward?1:-1)*7*pulse);
                }
            }
        });
        glide.start();
        return d;
    }

    void reveal(View content,boolean selection){
        if(!enabled())return;
        content.setAlpha(.45f);
        content.setTranslationY(dp(selection?4:12));
        content.animate().alpha(1).translationY(0).setDuration(selection?145:235)
            .setInterpolator(new DecelerateInterpolator(1.7f)).start();
    }

    FrameLayout layer;
    View anchor;
    ValueAnimator transition;
    boolean closing;
    Runnable pending;
    EditText field;
    interface Step {void draw(float p);}
    Step step;
    float progress;
    boolean open(){return layer!=null;}
    Dialog owner;
    boolean begin(String label){return begin(label,null,null);}
    boolean begin(String label,View source,Dialog dialog){
        if(open())return false;
        anchor=source;owner=dialog;
        for(int i=0;source==null&&i<a.header.getChildCount();i++){
            View v=a.header.getChildAt(i);
            if(label.equals(v.getContentDescription()))anchor=v;
        }
        if(anchor==null)return false;
        anchor.animate().cancel();anchor.setScaleX(1);anchor.setScaleY(1);anchor.setRotation(0);anchor.setTranslationY(0);
        layer=new FrameLayout(a);
        layer.setOnClickListener(v->close(null));
        if(owner==null)a.addContentView(layer,new ViewGroup.LayoutParams(-1,-1));
        else{
            owner.addContentView(layer,new ViewGroup.LayoutParams(-1,-1));
            owner.setOnKeyListener((d,k,e)->{
                if(k!=android.view.KeyEvent.KEYCODE_BACK)return false;
                if(e.getAction()==android.view.KeyEvent.ACTION_UP)close(null);
                return true;
            });
            layer.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View view){}
                public void onViewDetachedFromWindow(View view){
                    if(layer!=view||closing)return;
                    if(transition!=null){transition.removeAllListeners();transition.cancel();}
                    layer=null;owner=null;step=null;transition=null;anchor=null;
                    a.root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                }
            });
        }
        a.root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        progress=0;
        return true;
    }
    int[] position(View v){
        int[] xy=new int[2], origin=new int[2];
        v.getLocationInWindow(xy);layer.getLocationInWindow(origin);
        xy[0]-=origin[0];xy[1]-=origin[1];return xy;
    }
    void play(float to,Runnable done){
        if(transition!=null){transition.removeAllListeners();transition.cancel();}
        if(!enabled()){step.draw(progress=to);done.run();return;}
        transition=ValueAnimator.ofFloat(progress,to);
        transition.setDuration(to==1?285:205);
        transition.setInterpolator(new PathInterpolator(.22f,0,.12f,1));
        transition.addUpdateListener(v->step.draw(progress=(float)v.getAnimatedValue()));
        transition.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator animation){done.run();}
        });
        transition.start();
    }
    void close(Runnable action){
        if(!open()||closing)return;
        closing=true;
        if(field!=null)a.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(),0);
        play(0,()->{
            if(owner!=null){owner.setOnKeyListener(null);owner=null;}
            if(layer.getParent()!=null)((ViewGroup)layer.getParent()).removeView(layer);
            a.root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            layer=null;field=null;step=null;closing=false;transition=null;
            Runnable refresh=pending;pending=null;
            if(action!=null)action.run();else if(refresh!=null)refresh.run();
        });
    }
    void disclosure(LinearLayout title,View group,LinearLayout parent){
        View arrow=a.new Glyph("chevron",a.purple);
        arrow.setBackground(a.box(a.selectedBg,16,false));
        arrow.setRotation(a.sourcesExpanded?180:0);
        title.addView(arrow,new LinearLayout.LayoutParams(dp(32),dp(32)));
        title.setContentDescription(a.sourcesExpanded?"Collapse Sources":"Expand Sources");
        title.setOnClickListener(v->{
            a.sourcesExpanded=!a.sourcesExpanded;
            a.prefs.edit().putBoolean("sourcesExpanded",a.sourcesExpanded).apply();
            if(enabled()){
                android.transition.TransitionManager.beginDelayedTransition(parent,new android.transition.AutoTransition()
                    .setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER).setDuration(230));
                arrow.animate().rotation(a.sourcesExpanded?180:0).setDuration(255)
                    .setInterpolator(new OvershootInterpolator(1.1f)).start();
            }else arrow.setRotation(a.sourcesExpanded?180:0);
            group.setVisibility(a.sourcesExpanded?View.VISIBLE:View.GONE);
            title.setContentDescription(a.sourcesExpanded?"Collapse Sources":"Expand Sources");
        });
    }
    // Keep the pressed highlight under the pointer when it crosses a row boundary.
    void track(LinearLayout group,boolean horizontal){
        final View[] last={null};
        final android.graphics.drawable.GradientDrawable highlight=a.box((a.purple&0xffffff)|0x33000000,18,false);
        final ValueAnimator[] travel={null};
        for(int i=0;i<group.getChildCount();i++){
            View item=group.getChildAt(i);
            if(!item.isClickable())continue;
            item.setOnTouchListener((v,e)->{
                float x=e.getX()+v.getLeft(),y=e.getY()+v.getTop();
                View hit=null;
                for(int j=0;j<group.getChildCount();j++){
                    View child=group.getChildAt(j);
                    if(child.isClickable()&&x>=child.getLeft()&&x<child.getRight()&&y>=child.getTop()&&y<child.getBottom())hit=child;
                }
                boolean end=e.getActionMasked()==MotionEvent.ACTION_UP;
                View next=end||e.getActionMasked()==MotionEvent.ACTION_CANCEL?null:hit;
                if(last[0]!=next){
                    if(last[0]!=null){
                        View old=last[0];
                        old.animate().scaleX(1).scaleY(1).setDuration(enabled()?140:0).start();
                    }
                    if(next!=null){
                        if(travel[0]!=null)travel[0].cancel();
                        Rect dest=new Rect(next.getLeft(),next.getTop(),next.getRight(),next.getBottom());
                        if(last[0]==null||!enabled()){
                            highlight.setBounds(dest);group.getOverlay().add(highlight);
                        }else{
                            travel[0]=ValueAnimator.ofObject(new RectEvaluator(),new Rect(highlight.getBounds()),dest);
                            travel[0].addUpdateListener(anim->highlight.setBounds((Rect)anim.getAnimatedValue()));
                            travel[0].setDuration(115).start();
                        }
                        float scale=horizontal?.94f:.97f;
                        next.animate().scaleX(scale).scaleY(scale).setDuration(enabled()?85:0).start();
                        if(last[0]!=null)next.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    if(next==null){if(travel[0]!=null)travel[0].cancel();group.getOverlay().remove(highlight);}
                    last[0]=next;
                }
                if(end&&hit!=null)hit.performClick();
                return true;
            });
        }
    }
    void menu(boolean sort){options(sort?"Sort":"View options",null,null);}
    void options(String label,String[] custom,IntConsumer chosen){
        popup(label,null,null,custom,chosen);
    }
    void dots(View source,Dialog owner,String[] labels,IntConsumer chosen){
        popup("More",source,owner,labels,chosen);
    }
    void popup(String label,View source,Dialog dialog,String[] custom,IntConsumer chosen){
        boolean sort=label.equals("Sort");
        if(!begin(label,source,dialog))return;
        LinearLayout rows=a.vertical();
        ScrollView panel=new ScrollView(a);
        panel.setBackground(a.box(a.surface,22,true));panel.setClipToOutline(true);
        panel.setElevation(dp(9));panel.addView(rows);
        rows.setPadding(dp(6),dp(6),dp(6),dp(6));
        String[] labels=custom!=null?custom:sort?Arrays.copyOf(a.sortNames,a.sortNames.length+2):a.views;
        int count=a.sortNames.length;
        if(sort){labels[count]="Ascending";labels[count+1]="Descending";}
        for(int i=0;i<labels.length;i++){
            final int id=i;
            if(sort&&i==count)a.divider(rows);
            boolean active=custom==null&&(sort?(i<count?i==a.currentSort():(i==count)==a.ascending()):labels[i].equals(a.currentView()));
            TextView row=a.text(labels[i]+(active?"   ✓":""),16,active?a.purple:a.fg,active);
            row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(16),0,dp(12),0);
            if(active)row.setBackground(a.box(a.selectedBg,16,false));
            row.setOnClickListener(v->close(()->{
                if(chosen!=null){chosen.accept(id);return;}
                String key=a.browsingKey();
                if(!sort)a.prefs.edit().putString("view."+key,labels[id]).apply();
                else if(id<count)a.prefs.edit().putInt("sort."+key,id).apply();
                else a.prefs.edit().putBoolean("asc."+key,id==count).apply();
                a.loadBrowse();
            }));
            rows.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        int[] xy=position(anchor);
        int x=xy[0]+anchor.getWidth()/2,y=xy[1]+anchor.getHeight()/2;
        track(rows,false);
        int width=Math.min(dp(custom==null?216:230),a.root.getWidth()-dp(24));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width,-2,Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=Math.max(dp(12),Math.min(x+dp(22)-width,a.root.getWidth()-width-dp(12)));
        // Reserve space for the actual anchor and inset bars, including a bottom dock.
        int safeTop=a.root.getPaddingTop()+dp(8),safeBottom=a.root.getHeight()-a.root.getPaddingBottom()-dp(10);
        int gap=anchor.getHeight()/2+dp(3);
        int above=y-gap-safeTop,below=safeBottom-y-gap;
        rows.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int natural=rows.getMeasuredHeight();
        boolean up=natural>below&&above>below;
        int height=Math.min(natural,Math.max(dp(48),up?above:below));
        lp.height=height;
        lp.topMargin=up?y-gap-height:y+gap;
        layer.addView(panel,lp);
        panel.setPivotX(x-lp.leftMargin);panel.setPivotY(y-lp.topMargin);
        step=p->{
            anchor.setRotation((sort?12:-10)*p);
            panel.setScaleX(.12f+.88f*p);panel.setScaleY(.10f+.90f*p);
            panel.setAlpha(clamp(p*2));rows.setAlpha(clamp((p-.16f)*1.3f));
            layer.setBackgroundColor(Color.argb((int)(12*p),0,0,0));
        };
        step.draw(0);play(1,()->panel.sendAccessibilityEvent(32));
    }
    void search(){
        boolean home=a.screen.equals("Home");
        if(home&&!a.hasPermission){a.permission();return;}
        if(!begin(home?"Search all files":"Search"))return;
        int[] xy=position(anchor);
        int x=xy[0]+anchor.getWidth()/2,y=xy[1]+anchor.getHeight()/2;
        int start=a.root.getPaddingLeft()+dp(12),w=a.root.getWidth()-start-a.root.getPaddingRight()-dp(12);
        int h=dp(50),center=x-start;
        FrameLayout bar=new FrameLayout(a);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w,h,Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=start;lp.topMargin=y-h/2;layer.addView(bar,lp);
        View fill=new View(a);fill.setBackground(a.box(a.surface,25,true));bar.addView(fill);
        field=new EditText(a);
        field.setSingleLine(true);field.setHint("Search filenames");field.setHintTextColor(a.sub);
        field.setTextColor(a.fg);field.setTextSize(17);field.setBackground(null);
        field.setText(a.filter);field.setSelection(field.length());
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        FrameLayout.LayoutParams input=new FrameLayout.LayoutParams(-1,-1);
        input.setMargins(dp(48),0,dp(48),0);bar.addView(field,input);
        Runnable submit=()->{
            String query=field.getText().toString().trim();
            close(()->{
                if(home){a.remember();a.album=null;a.screen="All files";a.folder=null;a.masonryLimit=80;}
                a.filter=query;a.searching=!query.isEmpty();a.loadBrowse();
            });
        };
        field.setOnEditorActionListener((v,id,event)->{
            if(id==EditorInfo.IME_ACTION_SEARCH || (event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER&&event.getAction()==0)){
                submit.run();return true;
            }return false;
        });
        View lens=a.iconButton("search","Submit search",submit);
        View cancel=a.iconButton("close","Close search",()->close(a.searching?()->{
            a.searching=false;a.filter="";a.loadBrowse();
        }:null));
        bar.addView(lens,new FrameLayout.LayoutParams(h,h,Gravity.LEFT));
        bar.addView(cancel,new FrameLayout.LayoutParams(h,h,Gravity.RIGHT));
        anchor.setVisibility(View.INVISIBLE);
        step=p->{
            int l=Math.round((center-h/2)*(1-p)),r=Math.round((center+h/2)*(1-p)+w*p);
            fill.setLeft(l);fill.setRight(r);fill.setAlpha(p);
            lens.setTranslationX(l);lens.setRotation(-18*4*p*(1-p));
            field.setAlpha(clamp((p-.55f)*2.23f));cancel.setAlpha(field.getAlpha());
            for(int i=0;i<a.header.getChildCount();i++){
                View v=a.header.getChildAt(i);
                if(v==anchor)continue;
                v.setAlpha(1-clamp(p*1.8f));
                v.setTranslationX((v.getLeft()<anchor.getLeft()?-1:1)*dp(44)*p);
            }
            anchor.setVisibility(closing&&p==0?View.VISIBLE:View.INVISIBLE);
        };
        step.draw(0);
        play(1,()->{
            field.requestFocus();
            a.getSystemService(InputMethodManager.class).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);
        });
    }
}
