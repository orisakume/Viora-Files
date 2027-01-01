package com.viora.files;
import android.content.pm.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

final class Organize {
    final Viora v;final MainActivity a;
    Organize(Viora tools){v=tools;a=v.a;}
    void stats(){
        ArrayList<MainActivity.Item> snapshot=a.index;
        long[] sizes=new long[a.types.length];
        HashMap<File,Long> dirs=new HashMap<>();
        v.job("Analysing storage",j->{
            for(MainActivity.Item item:snapshot){
                j.tick(0);if(item.type>=0)sizes[item.type]+=item.size;
                for(File dir=item.file.getParentFile();dir!=null&&!dir.equals(a.storage);dir=dir.getParentFile())dirs.merge(dir,item.size,Long::sum);
            }
            List<File> order=new ArrayList<>(dirs.keySet());order.sort((x,y)->Long.compare(dirs.get(y),dirs.get(x)));return order;
        },order->{
            Viora.Panel p=v.new Panel("Storage analyser");
            StorageGraph.add(v,p,sizes);
            p.action("Large files · over 100 MB",()->{p.close();a.navigate("Large files");});
            p.note("Largest folders · includes subfolders");
            for(File f:order.subList(0,Math.min(order.size(),50)))p.row(f.getName()+"   "+a.size(dirs.get(f)),f.getPath(),()->{p.close();a.openFolder(f);});
            p.show();
        });
    }
    void cleanup(){
        String[] choices={"Duplicates","APKs older than 90 days","Empty folders","Downloads over 50 MB","Archives older than 90 days"};
        v.choose("Review cleanup candidates",choices,k->{
            if(k==0){a.findDuplicates();return;}
            ArrayList<MainActivity.Item> snapshot=a.index;
            v.job("Looking for candidates",j->{
                ArrayList<File> files=new ArrayList<>();
                if(k==2){
                    ArrayDeque<File> dirs=new ArrayDeque<>();dirs.add(a.storage);
                    while(!dirs.isEmpty()){
                        j.tick(0);File dir=dirs.pop();File[] children=dir.listFiles();if(children==null)continue;
                        if(children.length==0&&!dir.equals(a.storage))files.add(dir);
                        for(File child:children)if(!child.getName().startsWith(".")&&!child.getName().equals("Android")&&!Files.isSymbolicLink(child.toPath())&&child.isDirectory())dirs.push(child);
                    }
                }else for(MainActivity.Item i:snapshot){
                    j.tick(0);
                    boolean old=i.modified>0&&i.modified<System.currentTimeMillis()-90L*86400000L;
                    if(k==1&&old&&i.type==4||k==3&&i.size>50*StorageUnits.MB&&i.file.getPath().startsWith(a.storage+"/Download/")||k==4&&old&&i.type==5)files.add(i.file);
                }
                return files;
            },files->{
                if(files.isEmpty()){a.toast("No candidates found");return;}
                v.list(choices[k],files,true,chosen->a.prompt().setTitle("Move "+chosen.size()+" to Recently deleted?").setMessage("These may still be useful. Only selected items will move.").setNegativeButton("Cancel",null).setPositiveButton("Move to trash",(d,n)->v.job("Cleanup",j->{
                    int count=0;for(File file:chosen){j.step(file.getName());
                        if(k==2){String[] children=file.list();if(children==null||children.length!=0)continue;}
                        a.trash.add(file);count++;}
                    return count+" moved to Recently deleted";
                },v::finished)).show(),"Review");
            });
        });
    }
    void properties(File f){
        v.job("Reading properties",j->{
            BasicFileAttributes at=Files.readAttributes(f.toPath(),BasicFileAttributes.class);
            String info=f.getPath()+"\n\n"+(f.isDirectory()?"Folder":ShareProvider.mime(f))+"\n"+a.size(f.length())+" ("+f.length()+" bytes)\nModified  "+a.date(at.lastModifiedTime().toMillis())+"\nCreated  "+a.date(at.creationTime().toMillis());
            if(f.isDirectory()){
                ArrayDeque<File> queue=new ArrayDeque<>();queue.add(f);long size=0;int n=0;
                while(!queue.isEmpty()){j.tick(0);File[] kids=queue.pop().listFiles();if(kids==null)continue;
                    for(File child:kids)if(!Files.isSymbolicLink(child.toPath())){if(child.isDirectory())queue.push(child);else{n++;size+=child.length();}}}
                info+="\nContents  "+n+" files · "+a.size(size);
            }else{
                BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),options);
                if(options.outWidth>0)info+="\n"+options.outWidth+" × "+options.outHeight+" px";
                if(Viora.ext(f).equals("apk")){
                    PackageInfo p=a.getPackageManager().getPackageArchiveInfo(f.getPath(),0);
                    if(p!=null)info+="\nPackage  "+p.packageName+"\nVersion  "+p.versionName+" ("+p.getLongVersionCode()+")\nMinimum SDK  "+p.applicationInfo.minSdkVersion+"\nTarget SDK  "+p.applicationInfo.targetSdkVersion+"\n"+(a.isInstalled(f)?"Installed":"Not installed");
                }
            }return info;
        },info->a.prompt().setTitle(f.getName()).setMessage(info).setPositiveButton("OK",null).setNeutralButton("Copy location",(d,k)->v.copy(f.getPath())).show());
    }
    void rename(List<File> files){
        Viora.Panel p=v.new Panel("Batch rename");p.note("Set a base name and starting number. Extensions stay unchanged.");
        EditText name=p.input("Base name","File"),start=p.input("Start at","1");
        LinearLayout preview=a.vertical();p.body.addView(preview);ArrayList<File> targets=new ArrayList<>();
        Runnable render=()->{
            targets.clear();preview.removeAllViews();String prefix=name.getText().toString().trim();
            try{
                int number=Integer.parseInt(start.getText().toString());
                if(number<0||prefix.isEmpty()||prefix.contains("/")||prefix.indexOf(92)>=0)throw new IllegalArgumentException();
                for(File f:files){
                    String old=f.getName();int dot=old.lastIndexOf('.');
                    File to=new File(f.getParentFile(),prefix+" "+String.format(Locale.ROOT,"%03d",number++)+(dot>0&&!f.isDirectory()?old.substring(dot):""));
                    if(targets.size()<150){TextView row=a.text(old+"  →  "+to.getName(),14,a.fg,false);a.pad(row,5,10);preview.addView(row);}
                    targets.add(to);
                }
            }catch(Exception invalid){preview.addView(a.label("Enter a valid name and number",14));}
        };
        v.changed(name,render);v.changed(start,render);render.run();
        p.bottom("Rename "+files.size(),()->{
            if(targets.size()!=files.size())return;
            p.close();v.job("Batch rename",j->{
                for(File target:targets)if(target.exists())throw new IOException("Already exists: "+target);
                int n=0;
                try{
                    for(;n<files.size();n++){
                        File old=files.get(n),to=targets.get(n);j.step(old.getName());
                        Files.move(old.toPath(),to.toPath());a.updateReferences(old,to);
                    }
                }catch(IOException ex){
                    while(n-->0){File old=files.get(n),to=targets.get(n);if(!old.exists()&&to.renameTo(old))a.updateReferences(to,old);}
                    throw ex;
                }
                return n+(n==1?" item renamed":" items renamed");
            },v::finished);
        });p.show();
    }
    final ArrayList<File[]> reversals=new ArrayList<>();
    void transfer(List<File> files,File dir,boolean move){
        v.job(move?"Moving":"Copying",j->{
            reversals.clear();int n=0;
            for(File src:files){
                if(move&&dir.equals(src.getParentFile()))continue;
                j.step((++n)+" / "+files.size()+"  "+src.getName());
                File dest=FileOps.unique(dir,src.getName());FileOps.place(src,dest,move);
                if(move){a.updateReferences(src,dest);reversals.add(0,new File[]{dest,src});}
            }
            return n+" transferred to "+dir+(move?"\nQuick access → Undo transfer can move these back.":"");
        },msg->{a.clipboard.clear();v.finished(msg);});
    }
    void undo(){
        if(reversals.isEmpty()){a.toast("No recent moves to undo");return;}
        a.prompt().setTitle("Move "+reversals.size()+" items back?").setMessage("Existing files will never be replaced.").setNegativeButton("Cancel",null).setPositiveButton("Undo",(d,k)->v.job("Undo transfer",j->{
            while(!reversals.isEmpty()){
                File[] pair=reversals.get(0);j.step(pair[0].getName());
                if(pair[1].exists())throw new IOException("Original path is occupied");
                FileOps.place(pair[0],pair[1],true);a.updateReferences(pair[0],pair[1]);reversals.remove(0);
            }return "Moves undone";
        },v::finished)).show();
    }
    void split(){
        Viora.Panel p=v.new Panel("Split folders");LinearLayout panes=a.horizontal();p.content(panes);
        File[] dirs={a.folder==null?a.storage:a.folder,new File(a.storage,"Download")};
        for(int i=0;i<2;i++){
            int n=i;LinearLayout col=a.vertical();panes.addView(col,new LinearLayout.LayoutParams(0,-1,1));a.pad(col,4,4);
            TextView path=a.label("",13);a.pad(path,8,10);col.addView(path);
            ListView rows=new ListView(a);col.addView(rows,new LinearLayout.LayoutParams(-1,0,1));
            Runnable refresh=new Runnable(){public void run(){
                File dir=dirs[n];path.setText("↑  "+dir.getPath().replace(a.storage.getPath(),"Storage"));
                File[] contents=dir.listFiles(f->!f.getName().startsWith("."));
                if(contents==null)contents=new File[0];
                final File[] files=contents;
                Arrays.sort(files,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
                rows.setAdapter(new BaseAdapter(){
                    public int getCount(){return files.length;}public File getItem(int i){return files[i];}public long getItemId(int i){return i;}
                    public View getView(int i,View old,ViewGroup parent){File f=files[i];TextView t=a.text(f.getName()+(f.isDirectory()?"/":""),14,f.isDirectory()?a.purple:a.fg,f.isDirectory());a.pad(t,7,16);return t;}
                });
                rows.setOnItemClickListener((parent,item,pos,id)->{File f=files[pos];if(f.isDirectory()){dirs[n]=f;run();}else a.openFile(f,false);});
                rows.setOnItemLongClickListener((parent,item,pos,id)->{File f=files[pos];v.choose("To "+dirs[1-n].getName(),new String[]{"Copy","Move"},which->{p.close();transfer(Collections.singletonList(f),dirs[1-n],which==1);});return true;});
            }};
            path.setOnClickListener(b->{if(!dirs[n].equals(a.storage))dirs[n]=dirs[n].getParentFile();refresh.run();});refresh.run();
        }
        p.bottom("Hold an item to transfer it across",()->a.toast("Tap the path to go up"));p.show();
    }
}
