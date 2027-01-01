package com.viora.files;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.net.Uri;
import android.provider.*;
import android.database.Cursor;
import android.media.ThumbnailUtils;
import android.util.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.text.*;
import org.json.*;

public class MainActivity extends Activity {
 final Viora tools=new Viora(this);
 long lastScan;boolean foreground;
 @Override protected void onStop(){foreground=false;tools.guard.lock();super.onStop();}
 @Override protected void onDestroy(){tools.worker.shutdownNow();io.shutdownNow();indexing.shutdownNow();thumbs.shutdownNow();super.onDestroy();}

 final MotionUi ui=new MotionUi(this);
 final String[] types={"Photos","Videos","Audio","Documents","APKs","Archives","Other"};
 final String[] typeMarks={"▧","▶","♪","≡","APK","ZIP","◇"};
 final int[] typeColors={0xff237cf4,0xff7040e8,0xffeb851f,0xff06a6df,0xff42af59,0xffaa8056,0xff758095};
 final String[] mimeTypes={"image/*","video/*","audio/*","application/pdf","application/vnd.android.package-archive","application/zip","*/*"};
 final String[] sortNames={"Date taken","Date modified","Size","Filename","Type"};
 final String[] views={"List","Grid","Waterfall"};
 final ExecutorService io=Executors.newSingleThreadExecutor(), indexing=Executors.newSingleThreadExecutor(), thumbs=new ThreadPoolExecutor(2,3,15,TimeUnit.SECONDS,new ArrayBlockingQueue<Runnable>(96),new ThreadPoolExecutor.DiscardOldestPolicy());
 final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(24*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}};
 final File storage=Environment.getExternalStorageDirectory();
 SharedPreferences prefs; TrashStore trash; LinearLayout root,header,body; FrameLayout frame; LinearLayout dock; TextView title; BaseAdapter adapter;
 int bg,fg,sub,surface,line,purple,selectedBg; boolean dark,glass,motion;
 String screen="Home",filter=""; File folder; ArrayList<Item> index=new ArrayList<>(),shown=new ArrayList<>(); boolean scanning,loaded,hasPermission;
 ArrayList<Item> duplicateSnapshot=new ArrayList<>(); final LinkedHashSet<File> selected=new LinkedHashSet<>(); final ArrayList<File> clipboard=new ArrayList<>(); boolean cut;
 HashMap<File,TrashStore.Entry> trashItems=new HashMap<>(); int generation; boolean sourcesExpanded=true,searching=false; int masonryLimit=80; String modeKey; AbsListView currentList; int listPosition=0,listOffset=0; 
 static class Item {Item cover;int count;boolean excluded;int match;File file;String name,mime;int type;long size,modified,taken;int width,height;boolean dir;Item(File f,long t){file=f;name=f.getName();dir=f.isDirectory();size=dir?0:f.length();modified=f.lastModified();taken=t>0?t:modified;mime=ShareProvider.mime(f);type=dir?-1:kindName(name,mime);} Item(File f,String n,String m,long len,long modifiedMs,long t){file=f;name=n==null?f.getName():n;dir=false;size=len;modified=modifiedMs;taken=t>0?t:modified;mime=m==null?ShareProvider.mime(f):m;type=kindName(name,mime);}}
 static int kind(File f,String mime){if(f.isDirectory())return -1;return kindName(f.getName(),mime);}
 static int kindName(String name,String mime){String n=name.toLowerCase(Locale.ROOT);
 if(mime.startsWith("image/")||n.matches(".*\\.(heic|heif|raw|dng|avif|webp|jxl|svg)$"))return 0;
 if(mime.startsWith("video/")||n.matches(".*\\.(mkv|mov|avi|webm|ts|m4v)$"))return 1;
 if(mime.startsWith("audio/")||n.matches(".*\\.(flac|opus|m4a|aac|wav|ogg)$"))return 2;
 if(n.endsWith(".apk")||n.endsWith(".apks")||n.endsWith(".xapk"))return 4;
 if(n.matches(".*\\.(zip|rar|7z|tar|gz|bz2|xz|cbz)$"))return 5;
 if(mime.startsWith("text/")||n.matches(".*\\.(pdf|docx?|xlsx?|pptx?|odt|epub|csv|txt|rtf|md|json)$"))return 3;return 6;}
 public void onConfigurationChanged(android.content.res.Configuration config){
    super.onConfigurationChanged(config);
    if(ui.open())ui.close(null);
    if(root!=null){root.requestApplyInsets();root.requestLayout();}
 }
 public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("prefs",0);trash=new TrashStore(this);sourcesExpanded=prefs.getBoolean("sourcesExpanded",true);hasPermission=allowed();TrashJob.schedule(this);home();if(hasPermission)refreshIndex(); }
 public void onResume(){super.onResume();foreground=true;if(prefs==null)return;boolean a=allowed();if(a!=hasPermission){hasPermission=a;home();if(a)refreshIndex();}if(a&&!scanning&&SystemClock.elapsedRealtime()-lastScan>5000){refreshIndex();if(folder!=null&&selected.isEmpty()&&!screen.equals("Settings"))loadBrowse();}if(a&&screen.equals("APKs")&&folder==null&&!ui.open())loadBrowse();if(a&&prefs.getBoolean("autoTrash",true))io.execute(()->trash.expire());}
 boolean allowed(){return Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager():checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
 void permission(){if(Build.VERSION.SDK_INT>=30){try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}}else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,Manifest.permission.WRITE_EXTERNAL_STORAGE},4);}
 @Override public void onRequestPermissionsResult(int req,String[] p,int[] result){super.onRequestPermissionsResult(req,p,result);hasPermission=allowed();home();if(hasPermission)refreshIndex();}
 int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}
 void palette(){String theme=prefs.getString("theme","Light");dark=!theme.equals("Light");glass=prefs.getBoolean("glass",true);motion=prefs.getBoolean("motion",true);bg=theme.equals("AMOLED")?0xff000000:dark?0xff18171d:0xfffaf8fd;fg=dark?0xfff6f4fa:0xff131119;sub=dark?0xffb9b5c5:0xff666177;surface=dark?(theme.equals("AMOLED")?0xff131217:0xff24232b):0xfff4f1fa;line=dark?0xff35323f:0xffe4deeb;purple=dark?0xffc18bff:0xff7135e8;selectedBg=dark?0xff3d2957:0xffe9dfff;}
 GradientDrawable box(int c,int radius,boolean stroke){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));if(stroke)d.setStroke(dp(1),line);return d;}
 GradientDrawable glassBox(int radius,boolean vivid){if(!glass)return box(vivid?selectedBg:surface,radius,true);int a=dark?(vivid?0xff3b2358:0xff2e2738):(vivid?0xffe5d3fd:0xfff4edff);int b=dark?surface:0xfff9f5ff;GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(radius));d.setStroke(dp(1),dark?0xff504064:0xffded0f3);return d;}
 LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
 LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 TextView text(String s,float sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setIncludeFontPadding(false);return t;}
 TextView label(String s,float sp){return text(s,sp,fg,true);}
 void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
 void gap(LinearLayout l,int h){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
 void divider(LinearLayout l){View v=new View(this);v.setBackgroundColor(line);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
 TextView button(String s,Runnable run){TextView t=text(s,14,purple,true);t.setGravity(Gravity.CENTER);pad(t,12,12);t.setMinHeight(dp(48));t.setOnClickListener(v->run.run());t.setBackground(box(surface,16,false));return t;}
 void addWeighted(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),0,dp(3),0);l.addView(v,p);}
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void base(String name,boolean back){palette();root=vertical();root.setBackgroundColor(bg);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);}else v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());return in;});setContentView(root);root.requestApplyInsets();
 header=horizontal();header.setPadding(dp(14),dp(8),dp(10),dp(6));root.addView(header,new LinearLayout.LayoutParams(-1,dp(72)));
 if(back)header.addView(iconButton("back","Back",()->onBackPressed()),new LinearLayout.LayoutParams(dp(44),dp(48)));
 title=text(name,back?25:34,fg,true);title.setMaxLines(1);if(back)title.setAutoSizeTextTypeUniformWithConfiguration(14,25,1,TypedValue.COMPLEX_UNIT_SP);title.setEllipsize(android.text.TextUtils.TruncateAt.END);header.addView(title,new LinearLayout.LayoutParams(0,-1,1));
 frame=new FrameLayout(this);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));body=vertical();frame.addView(body,new FrameLayout.LayoutParams(-1,-1));
 }
 View iconButton(String name,String desc,Runnable r){Glyph g=new Glyph(name,fg);ui.press(g,name);g.setContentDescription(desc);g.setOnClickListener(v->r.run());return g;}
 void top(String icon,String desc,Runnable fn){header.addView(iconButton(icon,desc,fn),new LinearLayout.LayoutParams(dp(44),dp(48)));}
 class Glyph extends View{
 float pulse;
 android.animation.ValueAnimator beat;
 void play(){
   if(!ui.enabled())return;
   if(beat!=null)beat.cancel();
   beat=android.animation.ValueAnimator.ofFloat(0,1,-.14f,0);
   beat.setInterpolator(new android.view.animation.LinearInterpolator());beat.setDuration(345);
   beat.addUpdateListener(anim->{pulse=(float)anim.getAnimatedValue();invalidate();});beat.start();
 }
 protected void onDetachedFromWindow(){if(beat!=null)beat.cancel();pulse=0;super.onDetachedFromWindow();}
 String shape;int color;Paint p=new Paint(3);Glyph(String n,int c){super(MainActivity.this);shape=n;color=c;}protected void onDraw(Canvas canvas){super.onDraw(canvas);canvas.save();canvas.translate(getWidth()/2f-dp(12),getHeight()/2f-dp(12));canvas.scale(dp(24)/24f,dp(24)/24f);p.setColor(color);p.setStrokeWidth(1.9f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
 switch(shape.startsWith(TAG_PREFIX)?"Tag":shape){case "moveFile":canvas.drawRoundRect(2,6,21,20,2,2,p);canvas.drawLine(4,6,4,4,p);canvas.drawLine(4,4,10,4,p);canvas.drawLine(10,4,12,6,p);canvas.drawLine(7,13,16,13,p);canvas.drawLine(13,10,16,13,p);canvas.drawLine(13,16,16,13,p);break;case "Share":canvas.drawCircle(5,12,2.5f,p);canvas.drawCircle(18,5,2.5f,p);canvas.drawCircle(18,19,2.5f,p);canvas.drawLine(7,11,16,6,p);canvas.drawLine(7,13,16,18,p);break;
 case "Tags":case "Tag":{Path tag=new Path();tag.moveTo(3,3);tag.lineTo(12,3);tag.lineTo(21,12);tag.lineTo(12,21);tag.lineTo(3,12);tag.close();canvas.drawPath(tag,p);canvas.drawCircle(8,8,1.4f,p);break;}
 case "File Guard":case "Vault":{
 Path shield=new Path();shield.moveTo(12,2);shield.lineTo(21,6);shield.quadTo(21,18,12,22);shield.quadTo(3,18,3,6);shield.close();canvas.drawPath(shield,p);
 if(shape.equals("Vault")){canvas.drawCircle(12,10,2,p);canvas.drawLine(12,12,12,16,p);}else{canvas.scale(1+.18f*pulse,1+.18f*pulse,12,12);canvas.drawLine(8,12,11,15,p);canvas.drawLine(11,15,16,9,p);}break;}
 case "Pinned folders":canvas.drawLine(8,4,16,4,p);canvas.drawLine(9,4,7,14,p);canvas.drawLine(15,4,17,14,p);canvas.drawLine(5,14,19,14,p);canvas.drawLine(12,14,12,21,p);break;
 case "Storage analyser":canvas.drawArc(3,3,21,21,0,270-48*pulse,true,p);canvas.translate(pulse,-pulse);canvas.drawArc(14,2,22,10,270,90,true,p);break;
 case "Cleanup":canvas.rotate(-16*pulse,18,4);canvas.drawLine(19,3,11,12,p);canvas.drawLine(7,9,15,16,p);canvas.drawLine(7,9,3,18,p);canvas.drawLine(15,16,12,21,p);canvas.drawLine(3,18,12,21,p);break;
 case "Split folders":canvas.drawRoundRect(2,4,22,20,3,3,p);canvas.drawLine(12+3*pulse,5,12+3*pulse,19,p);break;
 case "Verify SHA-256":canvas.drawLine(9,4,6,20,p);canvas.drawLine(17,4,14,20,p);canvas.drawLine(4,9,21,9,p);canvas.drawLine(3,15,20,15,p);break;
 case "Image tools":canvas.drawRoundRect(3,3,21,21,3,3,p);canvas.drawCircle(9,9,2+pulse,p);canvas.drawLine(4,18,14,11,p);canvas.drawLine(14,11,20,17,p);break;
 case "ZIP tools":case "PDF tools":case "Document viewer":canvas.drawRoundRect(5,2,19,22,2,2,p);
 if(shape.equals("ZIP tools")){for(int y=5;y<18;y+=4)canvas.drawLine(11,y+2*pulse,13,y+2*pulse,p);}else{for(int y=7;y<18;y+=5)canvas.drawLine(8,y,16-(y==12?3:1)*pulse,y,p);}break;
 case "Recent files":canvas.drawCircle(12,12,9,p);canvas.save();canvas.rotate(55*pulse,12,12);canvas.drawLine(12,12,12,6,p);canvas.restore();canvas.drawLine(12,12,16,14,p);break;
 case "Home":canvas.drawLine(2,11,12,3,p);canvas.drawLine(12,3,22,11,p);canvas.drawLine(5,9,5,21,p);canvas.drawLine(19,9,19,21,p);canvas.drawLine(5,21,19,21,p);canvas.drawRoundRect(10,14,14,21,1,1,p);break;
 case "Batch rename":case "edit":canvas.drawLine(4,16,17,3,p);canvas.drawLine(17,3,21,7,p);canvas.drawLine(21,7,8,20,p);canvas.drawLine(8,20,3,21,p);canvas.drawLine(3,21,4,16,p);canvas.drawLine(14,6,18,10,p);break;
 case "Downloads & updates":case "Undo transfer":case "restore":canvas.drawArc(4,4,20,20,-140,292,false,p);canvas.drawLine(5,3,5,9,p);canvas.drawLine(5,9,11,9,p);canvas.drawLine(12,8,12,13,p);canvas.drawLine(12,13,15,15,p);break;
 case "chevron":canvas.drawLine(6,9,12,15,p);canvas.drawLine(12,15,18,9,p);break;
 case "trash":canvas.drawLine(3,6,21,6,p);canvas.drawLine(9,3,15,3,p);canvas.drawRoundRect(6,6,18,21,2,2,p);canvas.drawLine(10,10,10,17,p);canvas.drawLine(14,10,14,17,p);break;
 case "refresh":canvas.drawArc(4,4,20,20,-45,285,false,p);canvas.drawLine(18,3,18,8,p);canvas.drawLine(18,8,13,8,p);break;
 case "apps":canvas.drawRoundRect(3,4,21,20,3,3,p);canvas.drawLine(3,9,21,9,p);canvas.drawLine(9,9,9,20,p);break;
 case "Light":canvas.drawCircle(12,12,5,p);for(int j=0;j<8;j++){canvas.drawLine(12,2,12,4,p);canvas.rotate(45,12,12);}break;
 case "Dark":{Path moon=new Path();moon.moveTo(10,3);moon.cubicTo(-4,8,6,28,20,16);moon.cubicTo(12,17,8,10,10,3);canvas.drawPath(moon,p);break;}
 case "AMOLED":canvas.drawCircle(12,12,9,p);p.setStyle(Paint.Style.FILL);canvas.drawCircle(12,12,3,p);break;
 case "Favorites":{Path star=new Path();for(int j=0;j<10;j++){double angle=Math.PI*j/5-Math.PI/2;int r=j%2==0?10:5;float x=12+r*(float)Math.cos(angle),y=12+r*(float)Math.sin(angle);if(j==0)star.moveTo(x,y);else star.lineTo(x,y);}star.close();canvas.drawPath(star,p);break;}
 case "Downloads":canvas.save();canvas.translate(0,2.4f*pulse);canvas.drawLine(12,3,12,16,p);canvas.drawLine(7,11,12,16,p);canvas.drawLine(17,11,12,16,p);canvas.restore();canvas.drawLine(4,20,20,20,p);break;
 case "Bluetooth":{Path bt=new Path();bt.moveTo(6,6);bt.lineTo(17,16);bt.lineTo(11,21);bt.lineTo(11,3);bt.lineTo(17,8);bt.lineTo(6,18);canvas.drawPath(bt,p);break;}
 case "Add source":canvas.drawLine(5,12,19,12,p);canvas.drawLine(12+3*pulse,5,12+3*pulse,19,p);break;
 case "WhatsApp":canvas.drawRoundRect(3,4,21,18,5,5,p);canvas.drawLine(7,18,5,21,p);canvas.drawLine(8,11,16,11,p);break;
 case "Large files":canvas.drawLine(4,20,20,4,p);canvas.drawLine(11,4,20,4,p);canvas.drawLine(20,13,20,4,p);canvas.drawLine(4,11,4,20,p);canvas.drawLine(4,20,13,20,p);break;
 case "Find duplicates":canvas.drawRoundRect(3,3,15,15,2,2,p);canvas.translate(-3*pulse,-3*pulse);canvas.drawRoundRect(9,9,21,21,2,2,p);break;
 case "right":canvas.drawLine(9,6,15,12,p);canvas.drawLine(15,12,9,18,p);break;
 case "search":canvas.drawCircle(10,10,6.5f+pulse,p);canvas.drawLine(15,15,21,21,p);break;case "back":canvas.drawLine(5,12,20,12,p);canvas.drawLine(5,12,11,6,p);canvas.drawLine(5,12,11,18,p);break;case "close":canvas.drawLine(6,6,18,18,p);canvas.drawLine(18,6,6,18,p);break;case "sort":canvas.drawLine(3,5,19-6*pulse,5,p);canvas.drawLine(3,11,14,11,p);canvas.drawLine(3,17,10+4*pulse,17,p);canvas.translate(0,-2*pulse);canvas.drawLine(18,10,18,21,p);canvas.drawLine(15,18,18,21,p);canvas.drawLine(21,18,18,21,p);break;case "grid":for(int i=0;i<2;i++)for(int j=0;j<2;j++)canvas.drawRoundRect(3+i*10,3+j*10,11+i*10,11+j*10,1,1,p);break;case "list":for(int y=5;y<=19;y+=7){canvas.drawCircle(4,y,.7f,p);canvas.drawLine(8,y,21,y,p);}break;case "water":canvas.drawRoundRect(3,3,10,13,1,1,p);canvas.drawRoundRect(14,3,21,9,1,1,p);canvas.drawRoundRect(3,16,10,21,1,1,p);canvas.drawRoundRect(14,12,21,21,1,1,p);break;case "more":p.setStyle(Paint.Style.FILL);for(int y=5;y<=19;y+=7)canvas.drawCircle(12,y+(y-12)*.23f*pulse,1.6f+.35f*pulse,p);break;case "settings":canvas.rotate(35*pulse,12,12);canvas.drawCircle(12,12,6,p);canvas.drawCircle(12,12,2.5f,p);for(int i=0;i<8;i++){canvas.save();canvas.rotate(i*45,12,12);canvas.drawLine(12,2,12,6,p);canvas.restore();}break;default:canvas.drawRoundRect(3,6,21,19,2,2,p);canvas.drawLine(4,6,9,3,p);canvas.drawLine(9,3,14,6,p);}
 canvas.restore();}}
 ScrollView scroller(LinearLayout target){ScrollView s=new ScrollView(this);s.setFillViewport(false);s.setClipToPadding(false);s.setVerticalScrollBarEnabled(false);target.addView(s,new LinearLayout.LayoutParams(-1,0,1));return s;}
 LinearLayout scrollContent(int bottom){ScrollView s=scroller(body);LinearLayout c=vertical();c.setPadding(dp(16),dp(4),dp(16),dp(bottom));s.addView(c,new ScrollView.LayoutParams(-1,-2));return c;}
 void enterAnim(){if(motion){body.setAlpha(.65f);body.setTranslationY(dp(5));body.animate().alpha(1).translationY(0).setDuration(160).start();}}
 ArrayList<String> strings(String key,String[] defaults){ArrayList<String> x=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString(key,""));for(int i=0;i<a.length();i++)x.add(a.getString(i));return x;}catch(Exception e){return new ArrayList<>(Arrays.asList(defaults));}}
 void save(String key,List<String> vals){prefs.edit().putString(key,new JSONArray(vals).toString()).apply();}
 String nameFor(String key){return key.startsWith("/")?new File(key).getName():key;}
 String[] defaultDock={"Recents","Downloads","Photos","Videos"};
 void dock(boolean contextual){if(dock!=null&&dock.getParent()==frame)frame.removeView(dock);ArrayList<String> entries=contextual?new ArrayList<>(Arrays.asList("Share","Tag","Move","Delete","More")):strings("dock",defaultDock);
 if(entries.isEmpty())return;dock=contextual?horizontal():ui.createDock(entries);dock.setGravity(Gravity.CENTER);dock.setBackground(glassBox(40,false));dock.setElevation(dp(glass?5:1));
 FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(contextual?-1:-2,dp(entries.size()==1?60:66),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);lp.setMargins(dp(16),0,dp(16),dp(12));frame.addView(dock,lp);
 if(contextual&&ui.enabled()){dock.setScaleX(.92f);dock.setPivotX(0);dock.animate().scaleX(1f).setDuration(180).start();}
 for(String key:entries){LinearLayout cell=vertical();cell.setGravity(Gravity.CENTER);String sym=key.equals("Copy")?"▢":key.equals("Move")?"⇢":key.equals("Compress")?"▤":key.equals("Delete")?"⌫":key.equals("Recents")?"◷":key.equals("Downloads")?"↓":key.equals("Photos")?"▧":key.equals("Videos")?"▶":key.equals("Home")?"⌂":key.equals("Favorites")?"★":key.equals("Audio")?"♪":"▰";View i=ui.shortcut(key,sym,contextual||dock.getChildCount()==ui.target?purple:sub);cell.addView(i,new LinearLayout.LayoutParams(-1,dp(30)));if(entries.size()>1){TextView l=text(nameFor(key),10,fg,false);l.setGravity(Gravity.CENTER);l.setMaxLines(1);l.setAutoSizeTextTypeUniformWithConfiguration(8,10,1,TypedValue.COMPLEX_UNIT_SP);l.setEllipsize(android.text.TextUtils.TruncateAt.END);cell.addView(l,new LinearLayout.LayoutParams(-1,dp(15)));}ui.press(cell,key);cell.setContentDescription(key);dock.addView(cell,new LinearLayout.LayoutParams(0,-1,1));cell.setOnClickListener(v->{if(contextual&&key.equals("More"))selectionMenu(v);else if(contextual)action(key);else navigate(key);});cell.setOnLongClickListener(v->{if(!contextual){dockEditor();return true;}return false;});}
 }
 void redrawHome(){
    if(isDestroyed()||isFinishing())return;
    int y=body.getChildCount()==0?0:body.getChildAt(0).getScrollY();
    home();
    if(y!=0&&body.getChildCount()>0){View scroll=body.getChildAt(0);scroll.post(()->scroll.scrollTo(0,y));}
 }
 void home(){if(ui.open()){ui.pending=this::home;return;}trail.clear();album=null;screen="Home";folder=null;selected.clear();searching=false;filter="";base("Viora Files",false);title.setAutoSizeTextTypeUniformWithConfiguration(20,32,1,TypedValue.COMPLEX_UNIT_SP);top("search","Search all files",this::searchBar);top("more","More options",()->ui.options("More options",new String[]{"Customize dock","Settings"},n->{if(n==0)dockEditor();else{remember();settings();}}));
 LinearLayout c=scrollContent(100);if(!hasPermission){TextView note=text("Allow storage access to browse and manage your shared files. Viora Files works offline.",15,fg,false);pad(note,12,12);c.addView(note);c.addView(button("Grant file access",this::permission));gap(c,12);}
 LinearLayout storageCard=vertical();storageCard.setBackground(glassBox(22,true));pad(storageCard,16,14);storageCard.addView(label("Internal storage",18));long total=capacity(),used=Math.max(0,total-storage.getUsableSpace());TextView st=text(capacityText(used)+"  /  "+capacityText(total),23,fg,true);st.setMaxLines(1);st.setAutoSizeTextTypeUniformWithConfiguration(13,23,1,TypedValue.COMPLEX_UNIT_SP);gap(storageCard,8);storageCard.addView(st,new LinearLayout.LayoutParams(-1,dp(38)));gap(storageCard,8);ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(100);p.setProgress(total==0?0:(int)(100.0*used/total));p.setProgressTintList(android.content.res.ColorStateList.valueOf(purple));storageCard.addView(p,new LinearLayout.LayoutParams(-1,dp(6)));c.addView(storageCard);storageCard.setOnClickListener(v->openFolder(storage));gap(c,12);
 int[] counts=new int[7];for(Item it:index)if(it.type>=0&&!it.excluded)counts[it.type]++;for(int row=0;row<2;row++){LinearLayout r=horizontal();for(int j=0;j<3;j++){int k=row*3+j;LinearLayout card=vertical();card.setGravity(Gravity.CENTER);card.setBackground(box(surface,20,true));pad(card,4,6);ui.press(card,"category");View icon=new FileTypeIcon(k);card.addView(icon,new LinearLayout.LayoutParams(dp(36),dp(38)));gap(card,6);TextView t=label(types[k],14);t.setMaxLines(1);t.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,TypedValue.COMPLEX_UNIT_SP);t.setGravity(Gravity.CENTER);card.addView(t,new LinearLayout.LayoutParams(-1,dp(23)));gap(card,2);TextView n=text(loaded?String.valueOf(counts[k]):"—",12,sub,false);n.setGravity(Gravity.CENTER);card.addView(n);LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,dp(105),1);l.setMargins(dp(3),0,dp(3),0);r.addView(card,l);final String type=types[k];card.setOnClickListener(v->navigate(type));}c.addView(r);gap(c,8);}
 LinearLayout sh=horizontal();TextView h=label("Sources",19);sh.addView(h,new LinearLayout.LayoutParams(0,dp(48),1));c.addView(sh);
 {LinearLayout group=vertical();group.setBackground(glassBox(20,false));pad(group,12,0);ArrayList<String> sources=strings("sources",new String[]{"Downloads","Bluetooth","WhatsApp","App files"});for(String s:sources){LinearLayout row=sourceRow(nameFor(s),s.equals("Downloads")?"↓":s.equals("Bluetooth")?"ᛒ":s.equals("WhatsApp")?"◉":"▰",()->navigate(s));row.setOnLongClickListener(v->{prompt().setItems(new String[]{"Open","Remove source","Move up","Move down"},(d,k)->{int i=sources.indexOf(s);if(k==0)navigate(s);if(k==1)sources.remove(s);if(k==2&&i>0)Collections.swap(sources,i,i-1);if(k==3&&i<sources.size()-1)Collections.swap(sources,i,i+1);save("sources",sources);if(k!=0)home();}).show();return true;});group.addView(row);divider(group);}group.addView(sourceRow("Add source","＋",this::pickSource));c.addView(group);group.setVisibility(sourcesExpanded?View.VISIBLE:View.GONE);ui.disclosure(sh,group,c);}
 tools.quick(c);gap(c,14);if(!sources().contains("Favorites")){c.addView(sourceRow("Favorites","★",()->navigate("Favorites")));divider(c);}if(!sources().contains("Tags")){c.addView(sourceRow("Tags","",()->navigate("Tags")));divider(c);}c.addView(sourceRow("Recently deleted","⌫",()->navigate("Recently deleted")));divider(c);c.addView(sourceRow("Large files","↗",()->navigate("Large files")));divider(c);c.addView(sourceRow("Find duplicates","≋",this::findDuplicates));dock(false);}
 class FileTypeIcon extends View{final int k;Paint p=new Paint(3);FileTypeIcon(int kind){super(MainActivity.this);k=kind;setContentDescription(types[k]);}protected void onDraw(Canvas c){c.save();c.scale(getWidth()/36f,getHeight()/38f);Path path=new Path();path.moveTo(7,1);path.lineTo(23,1);path.lineTo(33,11);path.lineTo(33,33);path.quadTo(33,37,29,37);path.lineTo(7,37);path.quadTo(3,37,3,33);path.lineTo(3,5);path.quadTo(3,1,7,1);path.close();p.setColor(typeColors[k]);p.setStyle(Paint.Style.FILL);c.drawPath(path,p);p.setColor(0x55ffffff);Path fold=new Path();fold.moveTo(23,1);fold.lineTo(23,11);fold.lineTo(33,11);fold.close();c.drawPath(fold,p);p.setColor(Color.WHITE);switch(k){case 0:c.drawCircle(24,16,2,p);Path mountain=new Path();mountain.moveTo(10,28);mountain.lineTo(16,18);mountain.lineTo(20,23);mountain.lineTo(23,20);mountain.lineTo(28,28);mountain.close();c.drawPath(mountain,p);break;case 1:c.drawRoundRect(9,15,22,26,2,2,p);Path cam=new Path();cam.moveTo(23,18);cam.lineTo(28,15);cam.lineTo(28,26);cam.lineTo(23,23);cam.close();c.drawPath(cam,p);break;case 2:c.drawOval(11,23,18,29,p);c.drawRect(17,12,20,26,p);c.drawRoundRect(18,12,26,16,1,1,p);break;case 3:for(int i=0;i<3;i++)c.drawRoundRect(9,16+i*5,i==0?20:27,18+i*5,1,1,p);break;case 4:c.drawRoundRect(10,20,26,28,3,3,p);c.drawArc(10,13,26,28,180,180,true,p);p.setStrokeWidth(1.4f);c.drawLine(13,15,11,12,p);c.drawLine(23,15,25,12,p);p.setColor(typeColors[k]);c.drawCircle(15,20,1,p);c.drawCircle(21,20,1,p);break;default:for(int i=0;i<4;i++)c.drawRoundRect(16,13+4*i,20,16+4*i,1,1,p);}c.restore();}}
 TextView fileMark(int kind,boolean dir){int col=dir?0xff9667ee:typeColors[Math.max(0,kind)];TextView t=text(dir?"▰":typeMarks[Math.max(0,kind)],kind==4||kind==5?11:23,0xffffffff,true);t.setGravity(Gravity.CENTER);t.setBackground(box(col,9,false));return t;}
 LinearLayout sourceRow(String title,String mark,Runnable action){LinearLayout r=horizontal();View i=new Glyph(title.equals("Recently deleted")?"trash":title.equals("Settings")?"settings":title,purple);ui.press(r,title);i.setBackground(box(selectedBg,10,false));r.addView(i,new LinearLayout.LayoutParams(dp(34),dp(34)));TextView t=text(title,15,fg,false);t.setPadding(dp(12),0,0,0);r.addView(t,new LinearLayout.LayoutParams(0,dp(48),1));View arrow=new Glyph("right",sub);r.addView(arrow,new LinearLayout.LayoutParams(dp(22),dp(48)));r.setOnClickListener(v->action.run());return r;}
 String size(long b){if(b<1024)return b+" B";if(b<1024*1024)return String.format(Locale.US,"%.1f KB",b/1024.0);if(b<1024L*1024*1024)return String.format(Locale.US,"%.1f MB",b/1048576.0);return String.format(Locale.US,"%.1f GB",b/1073741824.0);}
 String date(long t){return new SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(new Date(t));}
 boolean rescanNeeded;
 void refreshIndex(){if(!hasPermission||scanning)return;scanning=true;lastScan=SystemClock.elapsedRealtime();indexing.execute(()->{HashMap<String,Long> taken=new HashMap<>();try(Cursor q=getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,new String[]{"_data","datetaken"},null,null,null)){if(q!=null)while(q.moveToNext())taken.put(q.getString(0),q.getLong(1));}catch(Exception ignored){}
 ArrayList<Item> cached=new ArrayList<>();try(Cursor db=getContentResolver().query(MediaStore.Files.getContentUri("external"),new String[]{"_data","_display_name","mime_type","_size","date_modified"},null,null,null)){
 if(db!=null)while(db.moveToNext()){String path=db.getString(0),mime=db.getString(2);if(path==null||mime==null||!path.startsWith(storage.getAbsolutePath()+File.separator)||path.contains("/Android/data/")||path.contains("/Android/obb/")||path.contains("/.pixelfiles-"))continue;File f=new File(path);if(!prefs.getBoolean("hidden",false)&&path.contains("/."))continue;cached.add(new Item(f,db.getString(1),mime,db.getLong(3),db.getLong(4)*1000L,taken.getOrDefault(path,0L)));}}
 catch(Exception ignored){} if(!cached.isEmpty())runOnUiThread(()->{if(!loaded){index=cached;loaded=true;if(screen.equals("Home")&&folder==null)redrawHome();else if(folder==null&&!screen.equals("Settings")&&!screen.equals("Defaults")&&!screen.equals("Dock")&&!searching)loadBrowse();}});
 ArrayList<Item> fresh=new ArrayList<>();HashSet<File> excluded=new HashSet<>();ArrayDeque<File> todo=new ArrayDeque<>();todo.add(storage);boolean showHidden=prefs.getBoolean("hidden",false);while(!todo.isEmpty()){File f=todo.removeFirst();
 boolean skipMedia=!showHidden&&(excluded.contains(f.getParentFile())||new File(f,".nomedia").exists());
 if(skipMedia)excluded.add(f);
 File[] children=f.listFiles();if(children==null)continue;for(File child:children){if((!showHidden&&child.getName().startsWith("."))||child.getName().startsWith(".pixelfiles-")||child.getAbsolutePath().startsWith(new File(storage,"Android/data").getAbsolutePath())||child.getAbsolutePath().startsWith(new File(storage,"Android/obb").getAbsolutePath()))continue;try{if(java.nio.file.Files.isSymbolicLink(child.toPath()))continue;}catch(Exception ignored){}if(child.isDirectory())todo.addLast(child);else if(child.isFile()){
 Item found=new Item(child,taken.getOrDefault(child.getAbsolutePath(),0L));
 found.excluded=skipMedia&&found.type>=0&&found.type<=2;fresh.add(found);
 }}}runOnUiThread(()->{index=fresh;loaded=true;scanning=false;if(rescanNeeded){rescanNeeded=false;refreshIndex();return;}if(screen.equals("Home")&&folder==null)redrawHome();else if(folder==null&&!screen.equals("Settings")&&!screen.equals("Dock")&&!screen.equals("Defaults")&&selected.isEmpty())loadBrowse();});});}
 void navigate(String key){if(tools.launch(key))return;if(key.equals("Home")){home();return;}if(!hasPermission){permission();return;}if(key.equals("Settings")){remember();settings();return;}
 if(key.equals("Default apps")){defaults();return;}
 if(key.equals("Customize dock")){dockEditor();return;}
 if(key.equals("Tags")){pickTag(Collections.emptyList());return;}
 if(key.equals("Search")){searchBar();return;}
 if(key.startsWith("/")){File target=new File(key);if(target.isFile())openFile(target,false);else openFolder(target);return;}if(key.equals("Find duplicates")){findDuplicates();return;}if(key.equals("Internal storage")){openFolder(storage);return;}if(key.equals("Downloads"))downloadType=-1;if(key.equals("Bluetooth")){openFolder(new File(storage,"Bluetooth"));return;}if(key.equals("WhatsApp")){File f=new File(storage,"Android/media/com.whatsapp/WhatsApp/Media");if(!f.exists())f=new File(storage,"WhatsApp/Media");openFolder(f);return;}if(key.equals("App files")){openFolder(new File(storage,"Android/media"));return;}remember();album=null;installedTab=false;screen=key;folder=null;selected.clear();filter="";searching=false;masonryLimit=80;loadBrowse();}
 void openFolder(File f){if(!f.isDirectory()){toast("Folder not available");return;}remember();album=null;screen=f.equals(storage)?"Internal storage":f.getName();folder=f;selected.clear();filter="";searching=false;masonryLimit=80;loadBrowse();}
 String browsingKey(){return folder==null?screen:"folder:"+folder.getAbsolutePath();}
 String currentView(){return prefs.getString("view."+browsingKey(),"List");}
 int currentSort(){return prefs.getInt("sort."+browsingKey(),screen.equals("Recents")?1:3);}
 boolean ascending(){return prefs.getBoolean("asc."+browsingKey(),!screen.equals("Recents"));}
 void loadBrowse(){if(ui.open()){ui.pending=this::loadBrowse;return;}listPosition=0;listOffset=0;currentList=null;int token=++generation;final int bucket=downloadType;final File dir=folder;final String cat=screen;final File chosenAlbum=album;final boolean group=albums(),installed=installedTab;final boolean hidden=prefs.getBoolean("hidden",false);final ArrayList<Item> snapshot=index;final String q=filter.toLowerCase(Locale.ROOT);final int sort=currentSort();final boolean asc=ascending();base(cat,true);if(!selected.isEmpty())title.setText(selected.size()+" selected");if(selected.isEmpty()){top(currentView().equals("Grid")?"grid":currentView().equals("Waterfall")?"water":"list","View options",this::viewPopup);top("search","Search",this::searchBar);top("sort","Sort",this::sortPopup);top("more","More options",this::morePopup);}else{top("close","Clear selection",()->{selected.clear();renderBrowse();});top("more","Selection options",this::morePopup);}
 if(dir!=null){TextView path=text(dir.getAbsolutePath().replace(storage.getAbsolutePath(),"Internal storage"),12,sub,false);path.setSingleLine(true);path.setEllipsize(android.text.TextUtils.TruncateAt.START);pad(path,16,5);body.addView(path);}
 section();if(searching&&selected.isEmpty())addSearch();TextView loading=text("Loading…",16,sub,false);loading.setGravity(Gravity.CENTER);body.addView(loading,new LinearLayout.LayoutParams(-1,0,1));dock(!selected.isEmpty());
 io.execute(()->{ArrayList<Item> result=new ArrayList<>();HashMap<File,TrashStore.Entry> tm=new HashMap<>();if(dir!=null){HashMap<File,Item> byFile=new HashMap<>();for(Item x:snapshot)if(dir.equals(x.file.getParentFile()))byFile.put(x.file,x);File[] files=dir.listFiles();if(files!=null)for(File f:files)if((hidden||!f.getName().startsWith("."))&&!f.getName().startsWith(".pixelfiles-")&&!f.getAbsolutePath().equals(new File(storage,"Android/data").getAbsolutePath())&&!f.getAbsolutePath().equals(new File(storage,"Android/obb").getAbsolutePath())){Item known=byFile.get(f);result.add(new Item(f,known==null?0:known.taken));}}
 else if(cat.equals("Recently deleted")){for(TrashStore.Entry e:trash.entries()){Item i=new Item(e.file,e.date);i.name=new File(e.original).getName();i.mime=ShareProvider.mime(new File(e.original));i.type=i.dir?-1:kind(new File(e.original),i.mime);i.modified=e.date;tm.put(e.file,e);result.add(i);}}
 else if(cat.equals("Duplicates")){Map<Integer,List<Item>> remaining=new LinkedHashMap<>();
 for(Item x:duplicateSnapshot)if(x.file.isFile()&&x.file.length()==x.size&&x.file.lastModified()==x.modified)
     remaining.computeIfAbsent(x.match,key->new ArrayList<>()).add(x);
 for(List<Item> members:remaining.values())if(members.size()>1)result.addAll(members);}
 else if(cat.equals("Favorites")||cat.startsWith(TAG_PREFIX)){for(String s:members(cat.equals("Favorites")?"favorites":cat)){File f=new File(s);if(f.exists())result.add(new Item(f,0));}}
 else {int k=Arrays.asList(types).indexOf(cat);for(Item i:snapshot)if((k<0||k==i.type&&!i.excluded)&&(!cat.equals("Large files")||i.size>100L*1024*1024))result.add(i);}
 if(dir==null&&cat.equals("Downloads")){
 String prefix=new File(storage,"Download").getAbsolutePath()+"/";
 result.removeIf(i->!i.file.getAbsolutePath().startsWith(prefix)||(bucket>=0&&i.type!=bucket));}
 if(dir==null&&cat.equals("APKs"))result.removeIf(i->isInstalled(i.file)!=installed);
 if(group)result=groupPhotos(result);
 else if(dir==null&&cat.equals("Photos")&&chosenAlbum!=null)result.removeIf(i->!chosenAlbum.equals(i.file.getParentFile()));
 if(!q.isEmpty())result.removeIf(i->!i.name.toLowerCase(Locale.ROOT).contains(q));Comparator<Item> cmp=(a,b)->{if(a.dir!=b.dir)return a.dir?-1:1;int v;switch(sort){case 0:v=Long.compare(a.taken,b.taken);break;case 1:v=Long.compare(a.modified,b.modified);break;case 2:v=Long.compare(a.size,b.size);break;case 4:v=a.mime.compareToIgnoreCase(b.mime);break;default:v=a.name.compareToIgnoreCase(b.name);}if(v==0)v=a.name.compareToIgnoreCase(b.name);return asc?v:-v;};result.sort(cat.equals("Duplicates")?Comparator.comparingInt((Item x)->x.match).thenComparing(cmp):cmp);if(cat.equals("Recents")&&q.isEmpty()&&result.size()>200)result=new ArrayList<>(result.subList(0,200));if(prefs.getString("view."+(dir==null?cat:"folder:"+dir.getAbsolutePath()),"List").equals("Waterfall"))for(int i=0;i<Math.min(result.size(),240);i++){Item x=result.get(i);if(x.type==0&&x.width==0){BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile((x.cover==null?x:x.cover).file.getAbsolutePath(),o);x.width=o.outWidth;x.height=o.outHeight;}}final ArrayList<Item> ready=result;final Map<String,String> labels=fileLabels();runOnUiThread(()->{if(token!=generation||!screen.equals(cat)||!Objects.equals(folder,dir))return;shown=ready;labelsByPath=labels;trashItems=tm;renderBrowse();});});
 }
 void renderBrowse(){if(ui.open()){ui.pending=this::renderBrowse;return;}boolean changing=currentList!=null;if(currentList!=null&&currentList.getChildCount()>0){listPosition=currentList.getFirstVisiblePosition();listOffset=currentList.getChildAt(0).getTop();}currentList=null;base(selected.isEmpty()?screen:selected.size()+" selected",true);if(selected.isEmpty()){top(currentView().equals("Grid")?"grid":currentView().equals("Waterfall")?"water":"list","View options",this::viewPopup);top("search","Search",this::searchBar);top("sort","Sort",this::sortPopup);top("more","More options",this::morePopup);}else{top("close","Clear selection",()->{selected.clear();renderBrowse();});top("more","Selection options",this::morePopup);}if(folder!=null){TextView path=text(folder.getAbsolutePath().replace(storage.getAbsolutePath(),"Internal storage"),12,sub,false);path.setSingleLine(true);pad(path,16,5);body.addView(path);}section();if(searching&&selected.isEmpty())addSearch();
 if(shown.isEmpty()){TextView msg=text(scanning&&folder==null?"Indexing files…":screen.equals("Duplicates")?"No duplicates found":"No files here",17,sub,false);msg.setGravity(Gravity.CENTER);body.addView(msg,new LinearLayout.LayoutParams(-1,0,1));}else if(currentView().equals("Waterfall")&&!screen.equals("Recently deleted")){LinearLayout c=scrollContent(105);LinearLayout cols=horizontal();cols.setGravity(Gravity.TOP);LinearLayout left=vertical(),right=vertical();addWeighted(cols,left);addWeighted(cols,right);c.addView(cols);int n=Math.min(masonryLimit,shown.size());for(int i=0;i<n;i++){Item item=shown.get(i);LinearLayout target=i%2==0?left:right;View tile=tile(item,true,i);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(8));target.addView(tile,p);}if(n<shown.size())c.addView(button("Load more",()->{masonryLimit+=80;renderBrowse();}));}
 else if(currentView().equals("Grid")&&!screen.equals("Recently deleted")){GridView grid=new GridView(this);grid.setColumnWidth(dp(105));grid.setNumColumns(GridView.AUTO_FIT);grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(8));grid.setVerticalSpacing(dp(8));grid.setPadding(dp(12),dp(4),dp(12),dp(100));grid.setClipToPadding(false);grid.setAdapter(new BaseAdapter(){public int getCount(){return shown.size();}public Object getItem(int p){return shown.get(p);}public long getItemId(int p){return p;}public View getView(int p,View old,ViewGroup parent){return tile(shown.get(p),false,p);}});body.addView(grid,new LinearLayout.LayoutParams(-1,0,1));currentList=grid;grid.setSelection(listPosition);}
 else{ListView list=new ListView(this);list.setPadding(dp(12),0,dp(12),dp(100));list.setClipToPadding(false);list.setDivider(new ColorDrawable(line));list.setDividerHeight(dp(1));list.setAdapter(new BaseAdapter(){public int getCount(){return shown.size();}public Object getItem(int p){return shown.get(p);}public long getItemId(int p){return p;}public View getView(int p,View old,ViewGroup parent){return bindRow(old,shown.get(p));}});body.addView(list,new LinearLayout.LayoutParams(-1,0,1));currentList=list;list.setSelectionFromTop(listPosition,listOffset);}
 if(!changing)ui.reveal(body,false);else ui.reveal(header,true);if(screen.equals("Recently deleted")&&!selected.isEmpty()){trashDock();}else if(!clipboard.isEmpty()&&folder!=null&&selected.isEmpty()){pasteDock();}else dock(!selected.isEmpty());}
 void searchBar(){
 View origin=header;
 for(int n=0;n<header.getChildCount();n++){View child=header.getChildAt(n);if(String.valueOf(child.getContentDescription()).startsWith("Search"))origin=child;}
 new ExplorerPages(tools).search(origin);
 }
 void addSearch(){TextView t=text("Search: "+filter+"   ×",14,purple,true);pad(t,16,8);body.addView(t);t.setOnClickListener(v->searchBar());}
 void viewPopup(){ui.menu(false);}
 void sortPopup(){ui.menu(true);}
 void morePopup(){String[] opts=albums()?new String[]{"Refresh"}:!selected.isEmpty()?new String[]{"Select all","Clear selection","Share","Add to favorites","Tag","Add to Sources"}:folder!=null?new String[]{"New folder","Refresh","Select all","Add folder to favorites","Paste"}:new String[]{"Refresh","Select all"};ui.options(selected.isEmpty()?"More options":"Selection options",opts,choice->{switch(opts[choice]){case "Select all":for(Item x:shown)selected.add(x.file);renderBrowse();break;case "Clear selection":selected.clear();renderBrowse();break;case "Refresh":refreshIndex();loadBrowse();break;case "New folder":nameDialog("New folder","",name->work("Creating folder",()->{File f=FileOps.unique(folder,name);if(!f.mkdir())throw new IOException("Cannot create folder");}));break;case "Share":share(new ArrayList<>(selected));break;case "Add to favorites":favoriteFiles(new ArrayList<>(selected));break;case "Tag":action("Tag");break;case "Add to Sources":ArrayList<String> paths=new ArrayList<>();for(File f:selected)paths.add(f.getAbsolutePath());addSources(paths);selected.clear();renderBrowse();break;case "Add folder to favorites":favoriteFiles(Collections.singletonList(folder));break;case "Paste":paste();break;}});}
 static class Holder {LinearLayout row;ImageView image;TextView check,name,meta,more,mark;}
 View bindRow(View old,Item item){Holder h;if(old!=null&&old.getTag() instanceof Holder)h=(Holder)old.getTag();else{h=new Holder();h.row=horizontal();pad(h.row,4,7);h.check=text("",20,purple,true);h.check.setGravity(Gravity.CENTER);h.row.addView(h.check,new LinearLayout.LayoutParams(dp(30),dp(46)));FrameLayout thumb=new FrameLayout(this);h.image=new ImageView(this);h.image.setScaleType(ImageView.ScaleType.CENTER_CROP);h.image.setClipToOutline(true);h.image.setBackground(box(surface,8,false));thumb.addView(h.image,new FrameLayout.LayoutParams(-1,-1));h.mark=text("",23,Color.WHITE,true);h.mark.setGravity(Gravity.CENTER);thumb.addView(h.mark,new FrameLayout.LayoutParams(-1,-1));h.row.addView(thumb,new LinearLayout.LayoutParams(dp(44),dp(44)));LinearLayout content=vertical();content.setPadding(dp(12),0,dp(4),0);h.name=text("",15,fg,true);h.name.setMaxLines(2);h.name.setEllipsize(android.text.TextUtils.TruncateAt.END);content.addView(h.name);gap(content,4);h.meta=text("",12,sub,false);content.addView(h.meta);h.row.addView(content,new LinearLayout.LayoutParams(0,-2,1));h.more=text("⋮",22,sub,true);h.more.setContentDescription("File options");h.more.setGravity(Gravity.CENTER);h.row.addView(h.more,new LinearLayout.LayoutParams(dp(40),dp(46)));h.row.setTag(h);}
 h.row.setBackgroundColor(selected.contains(item.file)?selectedBg:bg);h.check.setVisibility(selected.isEmpty()?View.GONE:View.VISIBLE);h.check.setText(selected.contains(item.file)?"☑":"☐");h.name.setText(item.name);TrashStore.Entry e=trashItems.get(item.file);h.meta.setText(item.match>0?matchDetails(item):item.cover!=null?item.count+(item.count==1?" photo  ·  ":" photos  ·  ")+item.file.getAbsolutePath().replace(storage.getAbsolutePath(),"Internal storage"):e!=null?size(item.size)+"  ·  "+Math.max(0,30-(System.currentTimeMillis()-e.date)/86400000L)+" days left":(item.dir?"Folder":size(item.size))+"  ·  "+date(item.modified));
 String badges=labelsByPath.get(item.file.getAbsolutePath());
 if(badges!=null)h.meta.append("\n"+badges);
 h.mark.setTextSize(item.type==4||item.type==5?11:23);h.mark.setText(item.dir?"▰":typeMarks[Math.max(0,item.type)]);h.mark.setBackground(box(item.dir?0xff9667ee:typeColors[Math.max(0,item.type)],8,false));h.mark.setVisibility(View.VISIBLE);h.image.setScaleType(item.type==4||FilePreview.supported(item.name)?ImageView.ScaleType.CENTER_INSIDE:ImageView.ScaleType.CENTER_CROP);h.image.setImageDrawable(null);h.image.setContentDescription(null);h.image.setTag(null);loadThumb(item.cover==null?item:item.cover,h.image,h.mark,160);h.more.setVisibility(item.cover==null?View.VISIBLE:View.GONE);h.row.setOnClickListener(v->tap(item));h.check.setOnClickListener(v->toggle(item.file));h.row.setOnLongClickListener(v->{if(item.cover!=null)return false;toggle(item.file);return true;});h.more.setOnClickListener(v->fileMenu(item,h.more));return h.row;}
 View tile(Item i,boolean masonry,int pos){LinearLayout l=vertical();l.setBackground(box(selected.contains(i.file)?selectedBg:bg,10,false));FrameLayout pic=new FrameLayout(this);ImageView img=new ImageView(this);img.setScaleType(i.type==4||FilePreview.supported(i.name)?ImageView.ScaleType.CENTER_INSIDE:ImageView.ScaleType.CENTER_CROP);img.setBackground(box(surface,10,false));img.setClipToOutline(true);pic.addView(img,new FrameLayout.LayoutParams(-1,-1));TextView mark=fileMark(i.type,i.dir);FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(dp(45),dp(50),Gravity.CENTER);pic.addView(mark,mp);int w=(getResources().getDisplayMetrics().widthPixels-dp(masonry?44:40))/(masonry?2:3);int h=masonry&&i.type==0&&i.width>0&&i.height>0?(int)(w*Math.max(.55f,Math.min(1.8f,(float)i.height/i.width))):w;pic.setBackground(box(surface,10,false));l.addView(pic,new LinearLayout.LayoutParams(-1,h));loadThumb(i.cover==null?i:i.cover,img,mark,masonry?480:320);
 if(!selected.isEmpty()){TextView check=text(selected.contains(i.file)?"☑":"☐",23,Color.WHITE,true);check.setBackground(box(0xa0000000,8,false));FrameLayout.LayoutParams ch=new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.TOP|Gravity.LEFT);pic.addView(check,ch);}
 {TextView n=text(i.name,12,fg,true);n.setMaxLines(2);n.setEllipsize(android.text.TextUtils.TruncateAt.END);pad(n,3,4);l.addView(n);TextView s=text(i.match>0?matchDetails(i):i.cover!=null?i.count+(i.count==1?" photo":" photos"):i.dir?"Folder":size(i.size),11,sub,false);String badges=labelsByPath.get(i.file.getAbsolutePath());if(badges!=null)s.append("\n"+badges);pad(s,3,0);l.addView(s);}
 l.setContentDescription(i.name);l.setOnClickListener(v->tap(i));l.setOnLongClickListener(v->{if(i.cover!=null)return false;toggle(i.file);return true;});return l;}
 void loadThumb(Item i,ImageView view,View placeholder,int target){if(i.dir||(i.type!=0&&i.type!=1&&i.type!=2&&i.type!=4&&!FilePreview.supported(i.name)))return;String key=i.file.getAbsolutePath()+":"+i.modified+":"+i.size+":"+target;view.setTag(key);Bitmap b=cache.get(key);if(b!=null){view.setImageBitmap(b);view.setContentDescription("Preview");placeholder.setVisibility(View.INVISIBLE);return;}thumbs.execute(()->{Bitmap bmp=null;try{if(i.type==4){
 PackageManager pm=getPackageManager();String path=i.file.getAbsolutePath();
 PackageInfo info=pm.getPackageArchiveInfo(path,0);if(info==null||info.applicationInfo==null)return;
 ApplicationInfo app=info.applicationInfo;app.sourceDir=app.publicSourceDir=path;
 Drawable icon=app.loadIcon(pm);int n=Math.min(target,192);
 bmp=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);icon.setBounds(0,0,n,n);icon.draw(new Canvas(bmp));
 }else if(i.type==0){
 try{bmp=ThumbnailUtils.createImageThumbnail(i.file,new Size(target,target),null);}
 catch(Exception unavailable){bmp=ImageDecoder.decodeBitmap(ImageDecoder.createSource(i.file),(d,info,src)->{
 Size dim=info.getSize();d.setTargetSampleSize(Math.max(1,Math.max(dim.getWidth(),dim.getHeight())/target));});}
 }else if(i.type==1)bmp=ThumbnailUtils.createVideoThumbnail(i.file,new Size(target,target),null);else bmp=FilePreview.read(i.file,i.name,i.type,target);}catch(Exception ignored){}if(bmp!=null){cache.put(key,bmp);final Bitmap done=bmp;runOnUiThread(()->{if(key.equals(view.getTag())){view.setImageBitmap(done);view.setContentDescription("Preview");placeholder.setVisibility(View.INVISIBLE);}});}});}
 void toggle(File f){if(!selected.add(f))selected.remove(f);renderBrowse();}
 void tap(Item i){if(i.cover!=null){visitAlbum(i);return;}if(!selected.isEmpty()){toggle(i.file);return;}if(screen.equals("Recently deleted")){fileMenu(i,title);return;}if(i.dir)openFolder(i.file);else openFile(i.file,false);}
 void fileMenu(Item i,View anchor){
 if(screen.equals("Recently deleted")){
     ui.dots(anchor,null,new String[]{"Restore","Delete forever"},k->{selected.clear();selected.add(i.file);trashAction(k==1);});return;
 }
 ArrayList<String> choices=new ArrayList<>();
 String[] options=i.dir?new String[]{"Open","Copy","Move","Rename","Compress to ZIP","Add to favorites","Details","Delete"}:i.name.toLowerCase(Locale.ROOT).endsWith(".zip")?new String[]{"Open with","Extract here","Extract to…","Copy","Move","Rename","Share","Add to favorites","Details","Delete"}:new String[]{"Open with","Copy","Move","Rename","Compress to ZIP","Share","Add to favorites","Details","Delete"};if(!i.dir&&tools.docs.supports(i.file))choices.add("Preview");
 choices.add("Copy location");
 if(i.dir)choices.add("Pin / unpin");
 else choices.add("File tools");
 for(String s:options){
 if(s.equals("Add to favorites")){
 choices.add("Tag");choices.add("Add to Sources");
 if(members("favorites").contains(i.file.getAbsolutePath()))s="Remove from favorites";
 }choices.add(s);}ui.dots(anchor,null,choices.toArray(new String[0]),idx->{String s=choices.get(idx);switch(s){case "Preview":tools.open(i.file);break;
 case "Copy location":tools.copy(i.file.getPath());break;
 case "File tools":tools.fileTools(Collections.singletonList(i.file));break;
 case "Pin / unpin":tools.pin(i.file);break;
 case "Open":openFolder(i.file);break;case "Open with":openFile(i.file,true);break;case "Extract here":extract(i.file,i.file.getParentFile());break;case "Extract to…":pickFolder(storage,f->extract(i.file,f));break;case "Rename":renameFile(i.file);break;case "Tag":pickTag(Collections.singletonList(i.file));break;case "Add to Sources":addSources(Collections.singleton(i.file.getAbsolutePath()));break;case "Remove from favorites":favoriteFiles(Collections.singletonList(i.file));break;case "Share":share(Collections.singletonList(i.file));break;case "Add to favorites":favoriteFiles(Collections.singletonList(i.file));break;case "Details":tools.organize.properties(i.file);break;default:selected.clear();selected.add(i.file);action(s.equals("Compress to ZIP")?"Compress":s);break;}});}
 interface Operation{void run()throws Exception;}interface StringAction{void run(String s);}interface FolderAction{void run(File f);}
 void work(String label,Operation op){ProgressDialog d=progressDialog();d.setMessage(label+"…");d.setCancelable(false);d.show();io.execute(()->{String error=null;try{op.run();}catch(Exception e){error=e.getMessage()==null?"Operation failed":e.getMessage();}final String fail=error;runOnUiThread(()->{if(isFinishing())return;d.dismiss();toast(fail==null?"Done":fail);selected.clear();if(scanning)rescanNeeded=true;else refreshIndex();if(screen.equals("Home")&&folder==null)home();else loadBrowse();});});}
 void action(String key){
 if(key.equals("Share")){for(File file:selected)if(file.isDirectory()){toast("Compress folders before sharing");return;}share(new ArrayList<>(selected));return;}
 if(key.equals("Tag")){pickTag(new ArrayList<>(selected));return;}
 if(key.equals("More")){selectionMenu(dock.getChildAt(dock.getChildCount()-1));return;}ArrayList<File> files=new ArrayList<>(selected);if(files.isEmpty())return;if(key.equals("Copy")||key.equals("Move")){clipboard.clear();clipboard.addAll(files);cut=key.equals("Move");selected.clear();if(folder!=null)renderBrowse();else openFolder(storage);toast(files.size()+" files ready to "+(cut?"move":"copy"));return;}
 if(key.equals("Delete")){prompt().setTitle("Move "+files.size()+" item(s) to Recently deleted?").setMessage("Restore them from Recently deleted. Nothing is permanently removed now.").setNegativeButton("Cancel",null).setPositiveButton("Move to trash",(d,w)->work("Moving to trash",()->{for(File f:files)trash.add(f);})).show();}
 if(key.equals("Compress")){File dest=folder!=null?folder:files.get(0).getParentFile();nameDialog("Compress to ZIP","Archive.zip",name->tools.job("Compressing",j->{String n=name.toLowerCase(Locale.ROOT).endsWith(".zip")?name:name+".zip";File out=FileOps.unique(dest,n);FileOps.zip(files,out);return out.getPath();},tools::finished));}}
 void pasteDock(){dock=horizontal();dock.setBackground(glassBox(34,true));dock.setElevation(dp(5));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,dp(64),Gravity.BOTTOM);p.setMargins(dp(16),0,dp(16),dp(12));frame.addView(dock,p);addWeighted(dock,button("Cancel",()->{clipboard.clear();renderBrowse();}));addWeighted(dock,button((cut?"Move":"Paste")+" here ("+clipboard.size()+")",this::paste));}
 void paste(){if(folder!=null&&!clipboard.isEmpty())tools.organize.transfer(new ArrayList<>(clipboard),folder,cut);}
 void extract(File zip,File dest){tools.job("Extracting ZIP",j->{File out=FileOps.unique(dest,tools.clean(zip));FileOps.unzip(zip,out);return out.getPath();},tools::finished);}

 void trashAction(boolean permanent){ArrayList<TrashStore.Entry> list=new ArrayList<>();for(File f:selected){TrashStore.Entry e=trashItems.get(f);if(e!=null)list.add(e);}Runnable doIt=()->work(permanent?"Deleting permanently":"Restoring",()->{for(TrashStore.Entry e:list)if(permanent)trash.purge(e);else trash.restore(e);});if(permanent)prompt().setTitle("Permanently delete "+list.size()+" item(s)?").setMessage("This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete forever",(d,k)->doIt.run()).show();else doIt.run();}
    AlertDialog.Builder prompt(){
        return new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert){
            @Override public AlertDialog create(){
                AlertDialog alert=super.create();
                alert.setOnShowListener(d->{
                    stylePanel(alert);
                    for(int which:new int[]{-1,-2,-3}){
                        Button b=alert.getButton(which);
                        if(b==null||b.getVisibility()!=View.VISIBLE)continue;
                        b.setAllCaps(false);b.setTextColor(purple);
                        b.setBackground(box(which==-1?selectedBg:bg,20,false));pad(b,15,9);
                        ui.press(b,"button");
                    }
                });
                return alert;
            }
        };
    }
    void stylePanel(Dialog d){
        Window w=d.getWindow();
        w.setBackgroundDrawable(new InsetDrawable(box(bg,26,true),dp(12)));
        w.setDimAmount(.42f);
    }
    ProgressDialog progressDialog(){
        ProgressDialog d=new ProgressDialog(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);
        d.setOnShowListener(v->{stylePanel(d);Button b=d.getButton(-2);if(b!=null)b.setTextColor(purple);});
        return d;
    }
    void findDuplicates(){
        if(!hasPermission){permission();return;}
        prompt()
            .setTitle("Find duplicates")
            .setMessage("Compare readable, non-empty files by content. You choose what to keep.")
            .setNegativeButton("Cancel",null).setPositiveButton("Scan",(d,k)->scanDuplicates()).show();
    }
    void scanDuplicates(){new DuplicatePage(tools).scan();}
    String matchDetails(Item item){
        return "Group "+item.match+"  ·  "+size(item.size)+"\n"+item.file.getParent().replace(storage.getAbsolutePath(),"Internal storage");
    }
 void favorite(File f){if(f==null)return;ArrayList<String> a=strings("favorites",new String[0]);String path=f.getAbsolutePath();if(a.contains(path)){a.remove(path);toast("Removed from favorites");}else{a.add(path);toast("Added to favorites");}save("favorites",a);}

 void pickFolder(File dir,FolderAction action){io.execute(()->{File[] arr=dir.listFiles(File::isDirectory);ArrayList<File> children=new ArrayList<>();if(arr!=null)for(File f:arr)if(!f.getName().startsWith(".")&&!f.getAbsolutePath().contains("/Android/data")&&!f.getAbsolutePath().contains("/Android/obb"))children.add(f);children.sort(Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));runOnUiThread(()->{ArrayList<String> names=new ArrayList<>();names.add("Use this folder");boolean parent=!dir.equals(storage)&&dir.getParentFile()!=null;if(parent)names.add("↑ Parent folder");for(File f:children)names.add("▰  "+f.getName());prompt().setTitle(dir.getName().isEmpty()?"Choose folder":dir.getName()).setItems(names.toArray(new String[0]),(d,k)->{if(k==0)action.run(dir);else if(parent&&k==1)pickFolder(dir.getParentFile(),action);else pickFolder(children.get(k-(parent?2:1)),action);}).setNegativeButton("Cancel",null).show();});});}
 void openFile(File file,boolean forceChooser){if(!file.exists()){toast("File no longer exists");return;}String mime=ShareProvider.mime(file);int type=kind(file,mime);Intent launch=new Intent(Intent.ACTION_VIEW).setDataAndType(ShareProvider.uri(file),mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);String def=prefs.getString("default."+mime,prefs.getString("default.type."+type,""));if(!forceChooser&&def.isEmpty()&&tools.docs.supports(file)&&!prefs.contains("default."+mime)&&!prefs.contains("default.type."+type)){tools.open(file);return;}
 tools.remember(file);if(!forceChooser&&!def.isEmpty()){try{ComponentName component=ComponentName.unflattenFromString(def);boolean supported=false;for(ResolveInfo r:getPackageManager().queryIntentActivities(launch,PackageManager.MATCH_DEFAULT_ONLY))if(new ComponentName(r.activityInfo.packageName,r.activityInfo.name).equals(component))supported=true;if(!supported)throw new ActivityNotFoundException();launch.setComponent(component);startActivity(launch);return;}catch(Exception e){prefs.edit().remove("default."+mime).apply();launch.setComponent(null);}}
 appPicker(launch,null,false);}
 void share(List<File> files){ArrayList<Uri> uris=new ArrayList<>();for(File f:files)if(f.isFile())uris.add(ShareProvider.uri(f));if(uris.isEmpty()){toast("Select files to share");return;}Intent i=new Intent(uris.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE).setType(uris.size()==1?ShareProvider.mime(files.get(0)):"*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);if(uris.size()==1)i.putExtra(Intent.EXTRA_STREAM,uris.get(0));else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);startActivity(Intent.createChooser(i,"Share files"));}
    File album;
    boolean installedTab;
    final ArrayDeque<Runnable> trail=new ArrayDeque<>();
    void remember(){
        String page=screen, query=filter;
        File dir=folder, photos=album;
        boolean installed=installedTab;
        int first=currentList==null?0:currentList.getFirstVisiblePosition();
        int offset=currentList==null||currentList.getChildCount()==0?0:currentList.getChildAt(0).getTop();
        int scroll=body.getChildAt(0) instanceof ScrollView?body.getChildAt(0).getScrollY():0;
        trail.push(()->{
            generation++;selected.clear();
            if(page.equals("Settings")&&dir==null)settings();
            else if(page.equals("Home")&&dir==null)home();
            else {
                screen=page;folder=dir;album=photos;installedTab=installed;
                filter=query;searching=!query.isEmpty();loadBrowse();
                listPosition=first;listOffset=offset;return;
            }
            View content=body.getChildAt(0);
            if(content!=null)content.post(()->content.scrollTo(0,scroll));
        });
        if(trail.size()>32)trail.removeLast();
    }
    boolean albums(){return folder==null&&screen.equals("Photos")&&album==null&&!searching;}
    void visitAlbum(Item item){
        remember();album=item.file;filter="";searching=false;masonryLimit=80;loadBrowse();
    }
    ArrayList<Item> groupPhotos(List<Item> files){
        LinkedHashMap<File,Item> groups=new LinkedHashMap<>();
        for(Item f:files){
            File parent=f.file.getParentFile();
            if(parent==null)continue;
            Item group=groups.get(parent);
            if(group==null){
                group=new Item(parent,0);group.dir=true;group.type=0;
                group.modified=0;group.taken=0;group.size=0;
                if(parent.equals(storage))group.name="Internal storage";
                groups.put(parent,group);
            }
            group.count++;group.size+=f.size;group.taken=Math.max(group.taken,f.taken);
            if(group.cover==null||group.modified<f.modified){group.cover=f;group.modified=f.modified;}
        }
        return new ArrayList<>(groups.values());
    }
    boolean isInstalled(File file){
        try{
            PackageManager pm=getPackageManager();
            PackageInfo apk=pm.getPackageArchiveInfo(file.getAbsolutePath(),0);
            if(apk==null)return false;
            pm.getPackageInfo(apk.packageName,0);
            return true;
        }catch(Exception ignored){return false;}
    }
    int downloadType=-1;
    void section(){
        if(folder==null&&screen.equals("Downloads")){
            HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
            LinearLayout tabs=horizontal();pad(tabs,12,6);strip.addView(tabs);body.addView(strip);
            for(String name:new String[]{"All","Images","Videos","Audio","Documents","APKs","Archives","Others"}){
                int k=tabs.getChildCount()-1;boolean active=k==downloadType;
                TextView t=text(name,14,active?purple:sub,active);pad(t,14,10);
                if(active){t.setBackground(box(selectedBg,20,false));strip.post(()->strip.scrollTo(Math.max(0,t.getLeft()-dp(100)),0));}
                tabs.addView(t);t.setOnClickListener(view->{downloadType=k;selected.clear();loadBrowse();});
            }
        }
        if(screen.equals("Duplicates")&&folder==null){
            TextView summary=text("Matching files share a group number. Keep at least one copy.",13,sub,false);
            pad(summary,16,7);body.addView(summary);
        }
        if(folder!=null)return;
        if(screen.equals("APKs")){
            LinearLayout tabs=horizontal();pad(tabs,12,5);
            for(String name:new String[]{"Not installed","Installed"}){
                boolean target=name.equals("Installed");
                boolean active=target==installedTab;
                TextView tab=text(name,15,active?purple:sub,true);
                tab.setGravity(Gravity.CENTER);tab.setMinHeight(dp(46));tab.setSelected(active);
                tab.setBackground(box(active?selectedBg:surface,24,false));
                ui.press(tab,"tab");
                tab.setOnClickListener(v->{if(!active){selected.clear();installedTab=target;loadBrowse();}});
                addWeighted(tabs,tab);
            }
            body.addView(tabs);
        }
        if(screen.equals("Photos")){
            String label=album==null?(searching?"Photos / Search results":"Photos / Albums"):
                "Photos / Albums / "+album.getAbsolutePath().replace(storage.getAbsolutePath(),"Internal storage");
            TextView crumb=text(label,13,purple,true);pad(crumb,16,7);body.addView(crumb);
            if(album!=null)crumb.setOnClickListener(v->{if(!trail.isEmpty())trail.pop().run();});
        }
    }
    long capacity(){
        try{long bytes=getSystemService(android.app.usage.StorageStatsManager.class)
            .getTotalBytes(android.os.storage.StorageManager.UUID_DEFAULT);
            // Some Samsung builds report the marketed tier in GiB units.
            // Leave decimal capacities and raw filesystem sizes untouched.
            if("samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)
                    && bytes>=(8L<<30) && Long.bitCount(bytes)==1){
                long advertised=(bytes>>>30)*1_000_000_000L;
                if(advertised>=storage.getTotalSpace())return advertised;
            }
            return bytes;}
        catch(Exception unavailable){return storage.getTotalSpace();}
    }
    String capacityText(long bytes){
        return String.format(Locale.US,"%.1f GB",bytes/1e9).replace(".0 GB"," GB");
    }
    void settings(){
        screen="Settings";folder=null;album=null;selected.clear();searching=false;filter="";base("Settings",true);
        LinearLayout c=scrollContent(30);
        c.addView(label("Appearance",19));gap(c,12);
        LinearLayout themes=horizontal();
        for(String mode:new String[]{"Light","Dark","AMOLED"}){
            boolean active=mode.equals(prefs.getString("theme","Light"));
            LinearLayout tile=vertical();tile.setGravity(Gravity.CENTER);pad(tile,3,14);
            tile.setBackground(box(mode.equals("Light")?0xfff5f1ff:mode.equals("Dark")?0xff292635:Color.BLACK,20,active));
            int color=mode.equals("Light")?0xff5023a6:0xffe6d6ff;
            tile.addView(new Glyph(mode,color),new LinearLayout.LayoutParams(dp(34),dp(34)));
            gap(tile,7);TextView name=text(mode,13,color,true);name.setGravity(Gravity.CENTER);tile.addView(name);
            gap(tile,8);View dot=new View(this);dot.setBackground(box(active?color:0x445e5980,4,false));
            tile.addView(dot,new LinearLayout.LayoutParams(dp(active?27:7),dp(6)));
            tile.setSelected(active);tile.setContentDescription(mode);tile.setOnClickListener(v->changeTheme(v,mode));
            addWeighted(themes,tile);
        }
        ui.track(themes,true);c.addView(themes);gap(c,14);
        togglePref(c,"Liquid glass","Layered translucent surfaces","glass",true,this::settings);
        togglePref(c,"Smooth transitions","Menus, icons and dock motion","motion",true,()->palette());
        gap(c,12);c.addView(label("Shortcuts",19));gap(c,8);
        LinearLayout pair=horizontal();
        settingTile(pair,"Customize dock","grid",this::dockEditor);
        settingTile(pair,"Default apps","apps",this::defaults);c.addView(pair);gap(c,8);
        pair=horizontal();
        settingTile(pair,"Recently deleted","trash",()->navigate("Recently deleted"));
        settingTile(pair,"File Guard","File Guard",tools.guard::menu);
        c.addView(pair);gap(c,20);c.addView(label("Files",19));gap(c,8);
        togglePref(c,"Show hidden files","Include dot-prefixed files","hidden",false,this::refreshIndex);
        togglePref(c,"Auto-delete after 30 days","Only in Recently deleted. Restore before uninstalling.","autoTrash",true,()->TrashJob.schedule(this));
        gap(c,14);c.addView(sourceRow("Quick access","",()->new ExplorerPages(tools).customize()));gap(c,10);c.addView(sourceRow("Downloads & updates","",tools.updates::settings));
        gap(c,16);c.addView(text("Viora Files · 1.2 preview",13,sub,false));
    }
    void settingTile(LinearLayout row,String name,String glyph,Runnable action){
        LinearLayout tile=vertical();tile.setBackground(box(surface,19,true));pad(tile,12,12);
        tile.addView(new Glyph(glyph,purple),new LinearLayout.LayoutParams(dp(30),dp(30)));gap(tile,8);
        TextView label=text(name,14,fg,true);label.setMaxLines(2);label.setMinLines(2);tile.addView(label);
        tile.setOnClickListener(v->action.run());ui.press(tile,glyph);addWeighted(row,tile);
    }
    void changeTheme(View origin,String mode){
        if(mode.equals(prefs.getString("theme","Light")))return;
        int[] xy=new int[2];origin.getLocationInWindow(xy);
        int x=xy[0]+origin.getWidth()/2,y=xy[1]+origin.getHeight()/2;
        int scroll=body.getChildAt(0).getScrollY();
        View old=root;
        prefs.edit().putString("theme",mode).apply();
        settings();
        View next=root;
        View content=body.getChildAt(0);
        content.post(()->content.scrollTo(0,scroll));
        if(!ui.enabled())return;
        FrameLayout parent=(FrameLayout)next.getParent();
        parent.addView(old,0);
        next.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                v.removeOnLayoutChangeListener(this);
                int[] off=new int[2];v.getLocationInWindow(off);
                android.animation.Animator reveal=ViewAnimationUtils.createCircularReveal(v,x-off[0],y-off[1],0,(float)Math.hypot(v.getWidth(),v.getHeight()));
                reveal.setDuration(420);reveal.setInterpolator(new android.view.animation.DecelerateInterpolator());
                reveal.addListener(new android.animation.AnimatorListenerAdapter(){
                    public void onAnimationEnd(android.animation.Animator anim){parent.removeView(old);}
                });
                reveal.start();
            }
        });
    }
 void togglePref(LinearLayout c,String name,String desc,String key,boolean init,Runnable after){LinearLayout row=horizontal();LinearLayout notes=vertical();notes.addView(label(name,15));if(!desc.isEmpty()){gap(notes,4);notes.addView(text(desc,12,sub,false));}row.addView(notes,new LinearLayout.LayoutParams(0,-2,1));SquashToggle sw=new SquashToggle(this,prefs.getBoolean(key,init));sw.motionControl=key.equals("motion");sw.setContentDescription(name);
 row.addView(sw,new LinearLayout.LayoutParams(dp(54),dp(48)));
 if(key.equals("glass"))sw.onSettled(after);
 row.setOnTouchListener((v,event)->{sw.setPressed(event.getActionMasked()==MotionEvent.ACTION_DOWN||event.getActionMasked()==MotionEvent.ACTION_MOVE);return false;});row.setBackground(box(surface,18,true));pad(row,14,12);row.setOnClickListener(v->sw.toggle());sw.setOnCheckedChangeListener((b,on)->{prefs.edit().putBoolean(key,on).apply();if(after!=null&&!key.equals("glass"))after.run();});c.addView(row);gap(c,8);}
    void defaults(){
        boolean editing=screen.equals("Defaults");
        int y=editing?body.getChildAt(0).getScrollY():0;
        if(!editing)remember();
        screen="Defaults";folder=null;filter="";searching=false;selected.clear();base("Default apps",true);
        LinearLayout content=scrollContent(20);
        content.addView(label("File categories",18));gap(content,10);
        appGrid(content,types,false);gap(content,10);
        content.addView(label("Specific formats",18));gap(content,10);
        appGrid(content,new String[]{"png","jpg","webp","gif","heic","mp4","mkv","mov","avi","mp3","flac","pdf","docx","xlsx","txt","zip","rar","apk"},true);
        View scroll=body.getChildAt(0);scroll.post(()->scroll.scrollTo(0,y));
    }
    void appGrid(LinearLayout parent,String[] entries,boolean exact){
        LinearLayout row=null;
        for(int n=0;n<entries.length;n++){
            if(n%4==0){row=horizontal();row.setGravity(Gravity.TOP);parent.addView(row);gap(parent,16);}
            String label=entries[n];
            File sample=new File("sample."+label);
            String mime=exact?ShareProvider.mime(sample):mimeTypes[n];
            int type=exact?kind(sample,mime):n;
            String key=exact?"default."+mime:"default.type."+type;
            String stored=prefs.getString(key,"");
            ComponentName component=ComponentName.unflattenFromString(stored);
            Drawable icon=null;
            String status=exact&&!prefs.contains(key)?"Auto":"Ask";
            if(component!=null)try{
                ActivityInfo info=getPackageManager().getActivityInfo(component,0);
                icon=info.applicationInfo.loadIcon(getPackageManager());
                status=info.applicationInfo.loadLabel(getPackageManager()).toString();
            }catch(Exception missing){status="Ask";}
            LinearLayout cell=vertical();cell.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout circle=new FrameLayout(this);circle.setBackground(box(surface,29,true));
            View symbol;
            if(icon!=null){ImageView image=new ImageView(this);image.setImageDrawable(icon);symbol=image;}
            else if(exact){TextView ext=text(label.toUpperCase(Locale.ROOT),12,purple,true);ext.setGravity(Gravity.CENTER);symbol=ext;}
            else symbol=type==6?new Glyph("apps",purple):new FileTypeIcon(type);
            circle.addView(symbol,new FrameLayout.LayoutParams(dp(icon!=null?38:exact?50:29),dp(36),Gravity.CENTER));
            cell.addView(circle,new LinearLayout.LayoutParams(dp(54),dp(54)));gap(cell,5);
            if(!exact||icon!=null){TextView title=text(label,12,fg,true);title.setMaxLines(1);title.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,TypedValue.COMPLEX_UNIT_SP);title.setGravity(Gravity.CENTER);cell.addView(title,new LinearLayout.LayoutParams(-1,dp(20)));}
            TextView caption=text(status,11,sub,false);caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);caption.setGravity(Gravity.CENTER);cell.addView(caption);
            ui.press(cell,"apps");cell.setContentDescription(label+", "+status);
            cell.setOnClickListener(v->appPicker(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://"+getPackageName()+".files/sample."+label),mime),key,exact));
            row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        }
        for(int n=entries.length;n%4!=0;n++)row.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
    }
    void appPicker(Intent intent,String key,boolean exact){
        PackageManager pm=getPackageManager();
        LinkedHashMap<String,ResolveInfo> apps=new LinkedHashMap<>();
        for(ResolveInfo result:pm.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY)){
            ActivityInfo info=result.activityInfo;
            if(info==null||!info.enabled||!info.exported||info.packageName.equals(getPackageName()))continue;
            if(info.permission!=null&&checkSelfPermission(info.permission)!=PackageManager.PERMISSION_GRANTED)continue;
            apps.putIfAbsent(info.packageName,result);
        }
        if(key==null&&apps.isEmpty()){toast("No compatible app installed");return;}
        AlertDialog dialog=prompt().setTitle("Open with").setNegativeButton("Cancel",null).create();
        LinearLayout rows=vertical();pad(rows,12,6);ScrollView list=new ScrollView(this);list.addView(rows);
        if(key!=null){
            if(exact)rows.addView(button("Use category default",()->{prefs.edit().remove(key).apply();dialog.dismiss();defaults();}));
            rows.addView(button("Ask every time",()->{prefs.edit().putString(key,"").apply();dialog.dismiss();defaults();}));
            if(apps.isEmpty())rows.addView(text("No compatible app installed",14,sub,false));
        }
        for(ResolveInfo result:apps.values()){
            ActivityInfo info=result.activityInfo;
            ComponentName component=new ComponentName(info.packageName,info.name);
            LinearLayout row=horizontal();pad(row,12,10);
            ImageView icon=new ImageView(this);icon.setImageDrawable(info.applicationInfo.loadIcon(pm));
            row.addView(icon,new LinearLayout.LayoutParams(dp(38),dp(38)));
            TextView title=text(info.applicationInfo.loadLabel(pm).toString(),16,fg,true);pad(title,12,0);
            row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            if(key!=null&&component.flattenToString().equals(prefs.getString(key,"")))row.setBackground(box(selectedBg,18,false));
            ui.press(row,"apps");row.setOnClickListener(v->{
                dialog.dismiss();
                if(key!=null){prefs.edit().putString(key,component.flattenToString()).apply();defaults();}
                else try{startActivity(intent.setComponent(component));}catch(Exception e){toast("Unable to open this file");}
            });
            rows.addView(row);
        }
        dialog.setView(list);dialog.show();
    }
    Map<String,String> labelsByPath=Collections.emptyMap();
    Map<String,String> fileLabels(){
        HashMap<String,String> labels=new HashMap<>();
        for(String path:members("favorites"))labels.put(path,"★");
        for(String tag:tags())for(String path:members(TAG_PREFIX+tag)){
            String previous=labels.get(path);
            labels.put(path,(previous==null?"":previous+"  ")+"#"+tag);
        }
        return labels;
    }
    static final String TAG_PREFIX="Tag · ";
    static final String[] SOURCE_DEFAULTS={"Downloads","Bluetooth","WhatsApp","App files"};
    ArrayList<String> sources(){return strings("sources",SOURCE_DEFAULTS);}
    ArrayList<String> tags(){return strings("tagNames",new String[0]);}
    ArrayList<String> members(String list){return strings(list,new String[0]);}
    void addSources(Collection<String> paths){
        ArrayList<String> values=sources();
        for(String path:paths)if(!values.contains(path))values.add(path);
        save("sources",values);sourcesExpanded=true;prefs.edit().putBoolean("sourcesExpanded",true).apply();
        toast("Saved in Sources");
        if(screen.equals("Home")&&folder==null)home();
    }
    void pickSource(){
        ArrayList<String> choices=new ArrayList<>(Arrays.asList("Choose folder","Favorites","Tags","Recents","Photos","Videos","Audio","Documents","APKs","Archives","Downloads","Bluetooth","WhatsApp","App files","Recently deleted","Large files","Find duplicates","Settings"));
        for(String name:tags())choices.add(TAG_PREFIX+name);
        choices.addAll(Arrays.asList(tools.shortcuts));choices.removeAll(sources());
        prompt().setTitle("Add source").setItems(choices.toArray(new String[0]),(d,k)->{
            String choice=choices.get(k);
            if(choice.equals("Choose folder"))pickFolder(storage,f->addSources(Collections.singleton(f.getAbsolutePath())));
            else addSources(Collections.singleton(choice));
        }).show();
    }
    void pickTag(List<File> files){
        ArrayList<String> names=tags();
        ArrayList<String> labels=new ArrayList<>();
        for(String name:names){
            ArrayList<String> paths=members(TAG_PREFIX+name);
            boolean all=!files.isEmpty();
            for(File file:files)all&=paths.contains(file.getAbsolutePath());
            labels.add(all?"Remove · "+name:name);
        }
        labels.add("+ New tag");
        prompt().setTitle(files.isEmpty()?"Tags":"Tag selection").setItems(labels.toArray(new String[0]),(d,k)->{
            if(k==names.size()){
                nameDialog("New tag","",name->{
                    for(String existing:names)if(existing.equalsIgnoreCase(name)){toast("Tag already exists");return;}
                    names.add(name);save("tagNames",names);applyTag(files,name);
                });
            }else applyTag(files,names.get(k));
        }).show();
    }
    void applyTag(List<File> files,String name){
        String key=TAG_PREFIX+name;
        if(files.isEmpty()){navigate(key);return;}
        ArrayList<String> values=members(key);
        boolean remove=true;
        for(File file:files)if(!values.contains(file.getAbsolutePath()))remove=false;
        for(File file:files){
            String path=file.getAbsolutePath();
            if(remove)values.remove(path);else if(!values.contains(path))values.add(path);
        }
        save(key,values);selected.clear();loadBrowse();toast((remove?"Removed · ":"Tagged · ")+name);
    }
    void favoriteFiles(List<File> files){
        ArrayList<String> paths=members("favorites");
        boolean remove=true;
        for(File f:files)if(!paths.contains(f.getAbsolutePath()))remove=false;
        for(File f:files){
            String path=f.getAbsolutePath();
            if(remove)paths.remove(path);else if(!paths.contains(path))paths.add(path);
        }
        save("favorites",paths);selected.clear();loadBrowse();
        toast(remove?"Removed from favorites":"Added to favorites");
    }
    void updateReferences(File oldFile,File newFile){
        String old=oldFile.getAbsolutePath(),next=newFile.getAbsolutePath();
        ArrayList<String> keys=new ArrayList<>(Arrays.asList("favorites","sources","dock","opened","pinned"));
        for(String name:tags())keys.add(TAG_PREFIX+name);
        for(String key:keys){
            if(!prefs.contains(key))continue;
            ArrayList<String> values=members(key);boolean changed=false;
            for(int i=0;i<values.size();i++){
                String path=values.get(i);
                if(path.equals(old)||path.startsWith(old+"/")){
                    values.set(i,next+path.substring(old.length()));changed=true;
                }
            }
            if(changed)save(key,values);
        }
    }
    void selectionMenu(View source){
        ArrayList<File> files=new ArrayList<>(selected);
        if(files.isEmpty())return;
        File first=files.get(0);
        ArrayList<String> labels=new ArrayList<>(Arrays.asList("Copy","Details","Compress"));
        if(files.size()==1){
            labels.add("Rename");labels.add("Copy location");if(first.isDirectory())labels.add("Pin / unpin");
            if(first.getName().toLowerCase(Locale.ROOT).endsWith(".zip")){
                labels.add("Extract here");labels.add("Extract to…");
            }
        }
        if(files.size()>1)labels.add("Batch rename");labels.add("File tools");boolean all=true;
        ArrayList<String> favorites=members("favorites");
        for(File f:files)if(!favorites.contains(f.getAbsolutePath()))all=false;
        labels.add(all?"Remove from favorites":"Add to favorites");labels.add("Add to Sources");
        ui.dots(source,null,labels.toArray(new String[0]),k->{
            String key=labels.get(k);
            switch(key){
                case "Copy location":tools.copy(first.getPath());break;
                case "Pin / unpin":tools.pin(first);break;
                case "Batch rename":tools.organize.rename(files);break;
                case "File tools":tools.fileTools(files);break;
                case "Details":
                    if(files.size()==1){tools.organize.properties(first);break;}
                    long bytes=0;int dirs=0;
                    for(File f:files)if(f.isDirectory())dirs++;else bytes+=f.length();
                    String details=files.size()==1?first.getAbsolutePath()+"\n"+(first.isDirectory()?"Folder":size(bytes))+" · "+date(first.lastModified()):
                        (files.size()-dirs)+" files · "+size(bytes)+"\n"+dirs+" folders (contents excluded)";
                    prompt().setTitle(files.size()==1?first.getName():"Details").setMessage(details).setPositiveButton("OK",null).show();break;
                case "Rename":renameFile(first);break;
                case "Extract here":extract(first,first.getParentFile());break;
                case "Extract to…":pickFolder(storage,f->extract(first,f));break;
                case "Add to favorites":case "Remove from favorites":favoriteFiles(files);break;
                case "Add to Sources":
                    ArrayList<String> paths=new ArrayList<>();for(File f:files)paths.add(f.getAbsolutePath());
                    addSources(paths);selected.clear();renderBrowse();break;
                default:action(key);
            }
        });
    }
    void renameFile(File file){
        nameDialog("Rename",file.getName(),name->work("Renaming",()->{
            File dest=new File(file.getParentFile(),name);
            if(dest.exists())throw new IOException("A file with this name already exists");
            if(!file.renameTo(dest))throw new IOException("Unable to rename");
            updateReferences(file,dest);
            android.media.MediaScannerConnection.scanFile(this,new String[]{file.getAbsolutePath(),dest.getAbsolutePath()},null,null);
        }));
    }
    void dockEditor(){
        boolean editing=screen.equals("Dock");
        int offset=editing&&body.getChildAt(0)!=null?body.getChildAt(0).getScrollY():0;
        if(!editing)remember();
        folder=null;filter="";searching=false;screen="Dock";base("Customize dock",true);
        LinearLayout c=scrollContent(30);
        ArrayList<String> entries=strings("dock",defaultDock);
        c.addView(label("Your dock  ·  "+entries.size()+" / 4",18));gap(c,8);
        c.addView(text("Tap to remove. Hold a shortcut and drag it to reorder.",13,sub,false));
        gap(c,12);
        LinearLayout active=horizontal();active.setGravity(Gravity.TOP);
        active.setBackground(box(surface,24,true));pad(active,0,12);
        c.addView(active);
        for(int i=0;i<4;i++){
            final int slot=i;
            if(i>=entries.size()){
                View empty=new Glyph("Add source",sub);empty.setBackground(box(bg,30,true));
                LinearLayout holder=vertical();holder.setGravity(Gravity.CENTER_HORIZONTAL);
                holder.addView(empty,new LinearLayout.LayoutParams(dp(52),dp(52)));
                holder.setOnClickListener(v->toast("Choose a shortcut below"));
                active.addView(holder,new LinearLayout.LayoutParams(0,-2,1));
                continue;
            }
            String key=entries.get(i);
            View item=choice(key,true,()->{entries.remove(key);save("dock",entries);dockEditor();});
            item.setOnLongClickListener(v->v.startDragAndDrop(ClipData.newPlainText("Shortcut",key),new View.DragShadowBuilder(v),key,0));
            item.setOnDragListener((v,event)->{
                if(!(event.getLocalState() instanceof String))return false;
                switch(event.getAction()){
                    case DragEvent.ACTION_DRAG_ENTERED:v.setAlpha(.5f);break;
                    case DragEvent.ACTION_DRAG_EXITED:case DragEvent.ACTION_DRAG_ENDED:v.setAlpha(1);break;
                    case DragEvent.ACTION_DROP:
                        String source=(String)event.getLocalState();
                        if(entries.remove(source)){entries.add(slot,source);save("dock",entries);dockEditor();}
                        break;
                }
                return true;
            });
            active.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
        gap(c,22);c.addView(label("Available shortcuts",18));gap(c,12);
        LinkedHashSet<String> keys=new LinkedHashSet<>(Arrays.asList("Home","Recents","Downloads","Photos","Videos","Audio","Documents","APKs","Archives","Internal storage","Recently deleted","Favorites","Large files","Find duplicates"));
        keys.addAll(Arrays.asList("Settings","Search","Tags","All files","Default apps","Customize dock","Bluetooth","WhatsApp","App files"));
        for(String name:tags())keys.add(TAG_PREFIX+name);
        keys.addAll(Arrays.asList(tools.shortcuts));keys.addAll(sources());keys.removeAll(entries);keys.add("Custom folder");
        LinearLayout row=null;int index=0;
        for(String key:keys){
            if(index++%4==0){row=horizontal();row.setGravity(Gravity.TOP);c.addView(row);gap(c,14);}
            row.addView(choice(key,false,()->{
                if(entries.size()==4){toast("Remove a shortcut to make room");return;}
                if(key.equals("Custom folder"))pickFolder(storage,f->{
                    if(!entries.contains(f.getAbsolutePath()))entries.add(f.getAbsolutePath());
                    save("dock",entries);dockEditor();
                });
                else{entries.add(key);save("dock",entries);dockEditor();}
            }),new LinearLayout.LayoutParams(0,-2,1));
        }
        while(index++%4!=0)row.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        View scroll=body.getChildAt(0);scroll.post(()->scroll.scrollTo(0,offset));
        ui.reveal(active,true);
    }
    View choice(String key,boolean remove,Runnable click){
        LinearLayout cell=vertical();cell.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout circle=new FrameLayout(this);
        int type=Arrays.asList(types).indexOf(key);
        View icon=type>=0?new FileTypeIcon(type):ui.shortcut(key,"",purple);
        if(icon instanceof TextView)icon=new Glyph(key,purple);
        View disc=new View(this);disc.setBackground(box(remove?selectedBg:surface,28,true));
        circle.addView(disc,new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.CENTER));
        circle.addView(icon,new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.CENTER));
        TextView badge=text(remove?"−":"+",16,remove?fg:dark?Color.BLACK:Color.WHITE,true);
        badge.setGravity(Gravity.CENTER);badge.setIncludeFontPadding(false);
        badge.setBackground(box(remove?bg:purple,12,true));
        circle.addView(badge,new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.TOP|Gravity.RIGHT));
        cell.addView(circle,new LinearLayout.LayoutParams(dp(60),dp(58)));
        TextView name=text(nameFor(key),12,fg,false);name.setMaxLines(2);name.setGravity(Gravity.CENTER);
        name.setEllipsize(TextUtils.TruncateAt.END);cell.addView(name);
        cell.setContentDescription((remove?"Remove ":"Add ")+nameFor(key));ui.press(cell,key);
        cell.setOnClickListener(v->click.run());return cell;
    }

    void trashDock(){
        dock=horizontal();dock.setElevation(dp(7));dock.setBackground(glassBox(36,false));pad(dock,4,6);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(68),Gravity.BOTTOM);
        lp.setMargins(dp(12),0,dp(12),dp(12));frame.addView(dock,lp);
        for(boolean danger:new boolean[]{false,true}){
            int tint=danger?(dark?0xffffabab:0xffac2437):(dark?0xff2a1349:Color.WHITE);
            LinearLayout pill=horizontal();pill.setGravity(Gravity.CENTER);pill.setMinimumHeight(dp(54));
            pill.setBackground(box(danger?(dark?0xff481c29:0xffffe5e9):purple,28,false));
            pill.addView(new Glyph(danger?"trash":"restore",tint),new LinearLayout.LayoutParams(dp(24),dp(24)));
            TextView name=text(danger?"Delete forever":"Restore",14,tint,true);
            name.setMaxLines(1);name.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_SP);
            name.setGravity(Gravity.CENTER);name.setPadding(dp(5),0,0,0);
            pill.addView(name,new LinearLayout.LayoutParams(-2,dp(34)));
            pill.setOnClickListener(v->trashAction(danger));ui.press(pill,danger?"trash":"refresh");addWeighted(dock,pill);
        }
        ui.reveal(dock,true);
    }
    void nameDialog(String title,String preset,StringAction act){
        Dialog dialog=new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=vertical();panel.setBackground(box(bg,28,false));pad(panel,20,22);
        LinearLayout heading=horizontal();
        View symbol=new Glyph(title.equals("Rename")?"edit":title.equals("New tag")?"Tag":"folder",purple);
        symbol.setBackground(box(selectedBg,17,false));
        heading.addView(symbol,new LinearLayout.LayoutParams(dp(40),dp(40)));
        TextView caption=label(title,21);caption.setPadding(dp(12),0,0,0);heading.addView(caption);panel.addView(heading);
        gap(panel,18);
        EditText entry=new EditText(this);entry.setSingleLine();entry.setTextSize(17);entry.setTextColor(fg);
        entry.setHint("Enter a name");entry.setHintTextColor(sub);entry.setText(preset);
        entry.setBackground(box(surface,16,true));pad(entry,14,14);
        entry.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        panel.addView(entry,new LinearLayout.LayoutParams(-1,-2));
        TextView error=text("",13,dark?0xffffa9b1:0xffb51b34,false);error.setVisibility(View.GONE);panel.addView(error);
        gap(panel,18);
        LinearLayout actions=horizontal();panel.addView(actions);
        addWeighted(actions,button("Cancel",dialog::dismiss));
        Runnable confirm=()->{
            String name=entry.getText().toString().trim();
            if(name.isEmpty()||name.contains("/")||name.indexOf(92)>=0||name.equals(".")||name.equals("..")||name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>255){
                error.setText("Enter a valid name up to 255 bytes without slashes.");error.setVisibility(View.VISIBLE);return;
            }
            dialog.dismiss();if(!title.equals("Rename")||!name.equals(preset))act.run(name);
        };
        TextView ok=button(title.equals("Rename")?"Rename":"Create",confirm);
        ok.setBackground(box(purple,18,false));ok.setTextColor(dark?0xff2d1744:Color.WHITE);addWeighted(actions,ok);
        entry.setOnEditorActionListener((v,id,e)->{if(id!=6)return false;confirm.run();return true;});
        dialog.setContentView(panel);Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();window.setLayout(Math.min(dp(420),root.getWidth()-dp(32)),-2);
        entry.requestFocus();int dot=preset.lastIndexOf('.');
        entry.setSelection(0,dot>0?dot:preset.length());ui.reveal(panel,false);
    }
 @Override public void onBackPressed(){if(ui.open()){ui.close(null);return;}if(!selected.isEmpty()){selected.clear();renderBrowse();return;}if(searching){searching=false;filter="";loadBrowse();return;}if(!trail.isEmpty()){trail.pop().run();return;}if(!screen.equals("Home")){generation++;home();return;}super.onBackPressed();}
}
