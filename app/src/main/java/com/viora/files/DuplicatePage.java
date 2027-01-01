package com.viora.files;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.text.DateFormat;

final class DuplicatePage extends ExplorerPages {
 static final String[] filters={"All files","Photos","Videos","Audio","Documents","Others"};
 static final String[] buckets={"100 MB and up","10–100 MB","1–10 MB","100 KB–1 MB","Under 100 KB"};
 final Set<File> selected=new LinkedHashSet<>();
 final Set<Integer> collapsed=new HashSet<>();
 final List<Group> groups=new ArrayList<>();
 final List<Object> rows=new ArrayList<>();
 int filter,sort;
 String query="";
 String[] sorts={"Largest files","Most recoverable","Most copies","Name A–Z","Newest copy"};
 void sortGroups(){
    Comparator<Group> bySize=Comparator.comparingLong((Group g)->g.bytes).reversed();
    switch(sort){
        case 1:groups.sort(Comparator.comparingLong((Group g)->g.bytes*(g.files.size()-1)).reversed());break;
        case 2:groups.sort(Comparator.comparingInt((Group g)->g.files.size()).reversed().thenComparing(bySize));break;
        case 3:groups.sort(Comparator.comparing(g->g.files.get(0).getName(),String.CASE_INSENSITIVE_ORDER));break;
        case 4:groups.sort(Comparator.comparingLong((Group g)->g.files.get(g.files.size()-1).lastModified()).reversed());break;
        default:groups.sort(bySize);
    }
 }
 void style(TextView t){
    t.setBackground(a.box(a.purple,20,false));t.setTextColor(a.dark?0xff210638:0xffffffff);a.ui.press(t,"tap");
 }
 Viora.Panel page,detail;
 TextView summary,bottom,smart,category,review;
 BaseAdapter adapter,copies;
 
 class Group {
    final List<File> files;final long bytes;final int type,bucket;
    Group(List<File> list){
        files=list;files.sort(Comparator.comparingLong(File::lastModified).thenComparing(File::getPath));
        File f=files.get(0);bytes=f.length();type=Math.min(5,1+MainActivity.kind(f,ShareProvider.mime(f)));
        bucket=bytes>=104857600?0:bytes>=10485760?1:bytes>=1048576?2:bytes>=102400?3:4;
    }
    int count(){int n=0;for(File f:files)if(selected.contains(f))n++;return n;}
    File representative(){
        if(query.isEmpty())return files.get(0);
        for(File f:files)if(f.getPath().toLowerCase(Locale.ROOT).contains(query))return f;
        return null;
    }
    boolean visible(){return (filter==0||filter==type)&&representative()!=null;}
    void extras(boolean on){selected.removeAll(files);if(on)selected.addAll(files.subList(1,files.size()));}
 }
 DuplicatePage(Viora v){super(v);}
 void scan(){
    if(a.scanning){a.toast("Finishing the file index. Try again shortly.");return;}
    List<File> files=new ArrayList<>();for(MainActivity.Item i:a.index)files.add(i.file);
    v.job("Finding duplicates",j->{
        j.step("Comparing "+files.size()+" files");
        for(List<File> match:DuplicateFinder.find(files,()->j.canceled,new File(a.getCacheDir(),"duplicates-v1")))groups.add(new Group(match));
        groups.sort((x,y)->Long.compare(y.bytes,x.bytes));return groups.size();
    },n->show());
 }
 void show(){
    page=v.new Panel("Duplicates");
    LinearLayout content=a.vertical();a.pad(content,12,4);page.content(content);
    EditText search=v.field("Search names or folders","");search.setVisibility(View.GONE);content.addView(search);
    v.changed(search,()->{query=search.getText().toString().trim().toLowerCase(Locale.ROOT);refresh();});
    page.bar.addView(a.iconButton("search","Search duplicates",()->{
        boolean on=search.getVisibility()!=View.VISIBLE;
        if(a.ui.enabled())android.transition.TransitionManager.beginDelayedTransition(content,new android.transition.AutoTransition().setDuration(155));
        search.setVisibility(on?View.VISIBLE:View.GONE);
        android.view.inputmethod.InputMethodManager keyboard=a.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(on){search.requestFocus();search.post(()->keyboard.showSoftInput(search,0));}
        else {search.setText("");keyboard.hideSoftInputFromWindow(search.getWindowToken(),0);}
    }),a.dp(44),a.dp(48));
    View sortIcon=a.new Glyph("sort",a.fg);sortIcon.setContentDescription("Sort duplicates");a.ui.press(sortIcon,"sort");
    page.bar.addView(sortIcon,a.dp(44),a.dp(48));
    sortIcon.setOnClickListener(b->{
        String[] options=sorts.clone();options[sort]+="  ✓";
        a.ui.popup("Duplicate order",b,page.dialog,options,k->{sort=k;sortGroups();refresh();});
    });
    LinearLayout card=a.horizontal();card.setBackground(a.box(a.selectedBg,18,false));a.pad(card,14,10);
    View symbol=a.new Glyph("Find duplicates",a.purple);card.addView(symbol,a.dp(46),a.dp(48));content.addView(card);
    content.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
        int visibility=b-t<a.dp(275)?View.GONE:View.VISIBLE;
        if(card.getVisibility()!=visibility)card.setVisibility(visibility);
    });
    summary=a.label("",19);a.pad(summary,10,4);a.addWeighted(card,summary);
    LinearLayout actions=a.horizontal();a.pad(actions,0,8);content.addView(actions);
    category=a.button("",()->v.choose("File type",filters,k->{filter=k;refresh();}));
    smart=a.button("",()->{boolean on=!all();for(Group g:groups)if(g.visible())g.extras(on);refresh();});
    style(smart);category.setBackground(a.box(a.surface,18,true));smart.setContentDescription("Select all duplicates");a.addWeighted(actions,category);a.addWeighted(actions,smart);
    ListView list=new ListView(a);list.setDivider(null);content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    adapter=new BaseAdapter(){
        public int getCount(){return rows.size();}
        public Object getItem(int i){return rows.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            Object o=getItem(i);
            if(o instanceof Integer){
                int k=(Integer)o,n=0;for(Group g:groups)if(g.visible()&&g.bucket==k)n++;
                TextView title=a.label(buckets[k]+"   ·   "+n+(n==1?" group     ":" groups     ")+(collapsed.contains(k)?"⌄":"⌃"),15);
                title.setBackground(a.box(a.surface,14,false));a.pad(title,12,11);return title;
            }
            Group g=(Group)o;File f=g.representative();LinearLayout line=row(f,g.files.size()+" copies  ·  "+a.size(g.bytes*(g.files.size()-1))+" extra");
            TextView badge=a.text(g.count()+"/"+g.files.size()+"  ›",15,a.purple,true);a.pad(badge,9,6);badge.setBackground(a.box(a.selectedBg,10,false));line.addView(badge);return line;
        }
    };list.setAdapter(adapter);
    list.setOnItemClickListener((parent,b,i,id)->{
        Object o=rows.get(i);if(o instanceof Integer){int k=(Integer)o;if(!collapsed.remove(k))collapsed.add(k);refresh();}
        else open((Group)o);
    });
    bottom=page.bottom("",this::confirm);style(bottom);refresh();page.show();
 }
 LinearLayout row(File f,String meta){
    LinearLayout line=a.horizontal();a.pad(line,4,10);line.addView(preview(f,58,50));LinearLayout text=a.vertical();a.pad(text,9,0);
    TextView name=a.label(f.getName(),15);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
    text.addView(name);text.addView(a.text(meta,12,a.sub,false));a.addWeighted(line,text);return line;
 }
 boolean all(){for(Group g:groups)if(g.visible()&&g.count()!=g.files.size()-1)return false;return true;}
 void refresh(){
    rows.clear();long bytes=0,total=0;int count=0,n=0,last=-1;
    for(Group g:groups){
        bytes+=g.bytes*g.count();if(!g.visible())continue;
        count+=g.files.size()-1;total+=g.bytes*(g.files.size()-1);n++;
        if(sort!=0){rows.add(g);continue;}if(g.bucket!=last){last=g.bucket;rows.add(last);}if(!collapsed.contains(last))rows.add(g);
    }
    if(n==0)summary.setText("No duplicates found");
    else{
        String amount=a.size(total);
        android.text.SpannableString text=new android.text.SpannableString(amount+" recoverable\n"+count+(count==1?" extra copy":" extra copies")+"  ·  "+n+(n==1?" group":" groups"));
        text.setSpan(new android.text.style.RelativeSizeSpan(1.45f),0,amount.length(),33);
        text.setSpan(new android.text.style.RelativeSizeSpan(.75f),text.toString().indexOf('\n')+1,text.length(),33);
        summary.setText(text);
    }
    category.setText(filters[filter]+"  ⌄");smart.setEnabled(n>0);smart.setText(n>0&&all()?"Clear selection":"Smart select");
    adapter.notifyDataSetChanged();
    String label=selected.isEmpty()?"0 B selected": "Review "+selected.size()+(selected.size()==1?" file  ·  ":" files  ·  ")+a.size(bytes);
    for(TextView t:new TextView[]{bottom,review})if(t!=null){t.setEnabled(!selected.isEmpty());t.setAlpha(selected.isEmpty()?.6f:1);t.setText(label);}
    if(copies!=null)copies.notifyDataSetChanged();
 }
 void open(Group g){
    File first=g.representative();detail=v.new Panel(first.getName());
    LinearLayout content=a.vertical();a.pad(content,14,4);detail.content(content);
    View hero=preview(first,-1,164);content.addView(hero);hero.setOnClickListener(b->a.openFile(first,false));
    TextView note=a.text("Keep suggests the oldest copy. Tap a thumbnail to preview.",13,a.sub,false);a.pad(note,4,8);content.addView(note);
    content.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
        int visibility=b-t<a.dp(330)?View.GONE:View.VISIBLE;
        if(hero.getVisibility()!=visibility){hero.setVisibility(visibility);note.setVisibility(visibility);}
    });
    TextView extras=a.button("Select extras",()->{g.extras(true);refresh();});content.addView(extras);
    ListView list=new ListView(a);content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    copies=new BaseAdapter(){
        public int getCount(){return g.files.size();}
        public File getItem(int i){return g.files.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            File f=getItem(i);LinearLayout line=row(f,f.getParent()+"\n"+a.size(g.bytes)+"  ·  "+DateFormat.getDateInstance().format(new Date(f.lastModified())));
            CheckBox check=new CheckBox(a);check.setChecked(selected.contains(f));check.setContentDescription("Select "+f.getName());line.addView(check,0);
            if(i==0&&!selected.contains(f))line.addView(a.text("Keep",13,a.purple,true));
            line.getChildAt(1).setOnClickListener(b->a.openFile(f,false));
            View.OnClickListener toggle=b->{
                if(!selected.remove(f)){
                    if(g.count()>=g.files.size()-1)a.toast("Keep at least one copy");else selected.add(f);
                }check.setChecked(selected.contains(f));refresh();
            };line.setOnClickListener(toggle);check.setOnClickListener(toggle);return line;
        }
    };list.setAdapter(copies);review=detail.bottom("",this::confirm);style(review);refresh();detail.show();
 }
 void confirm(){
    if(selected.isEmpty())return;
    StringBuilder paths=new StringBuilder("At least one copy will remain in each group. Restore from Recently deleted.\n");
    for(File f:selected)paths.append("\n").append(f.getPath());
    a.prompt().setTitle("Move "+selected.size()+(selected.size()==1?" file":" files")+" to Recently deleted?").setMessage(paths)
        .setNegativeButton("Cancel",null).setPositiveButton("Move to trash",(dialog,id)->{
            if(detail!=null)detail.close();page.close();
            v.job("Checking retained copies",j->{
                int moved=0;
                for(Group g:groups){
                    if(g.count()==0)continue;
                    File keep=null;for(File f:g.files)if(!selected.contains(f)&&f.isFile()){keep=f;break;}
                    if(keep==null)continue;
                    String stamp=DuplicateFinder.stamp(keep),hash=DuplicateFinder.hash(keep,false,()->j.canceled);
                    for(File f:g.files)if(selected.contains(f)&&f.isFile()){
                        String before=DuplicateFinder.stamp(f);
                        if(hash.equals(DuplicateFinder.hash(f,false,()->j.canceled))&&stamp.equals(DuplicateFinder.stamp(keep))&&before.equals(DuplicateFinder.stamp(f))){
                            j.tick(0);a.trash.add(f);moved++;
                        }
                    }
                }
                return moved+" moved to Recently deleted · "+(selected.size()-moved)+" skipped";
            },v::finished);
        }).show();
 }
}