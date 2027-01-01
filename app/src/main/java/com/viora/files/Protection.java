package com.viora.files;
import android.app.*;
import android.content.*;
import android.os.*;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

final class Protection {
    final Viora v;final MainActivity a;
    Protection(Viora v){this.v=v;a=v.a;}
    File privateDir(String name){File dir=new File(a.getFilesDir(),name);dir.mkdirs();return dir;}
    void vault(List<File> imports){
        File dir=privateDir("vault"),salt=new File(dir,"salt"),verify=new File(dir,"verify");
        boolean create=!verify.exists();
        Viora.Panel p=v.new Panel(create?"Set up vault":"Unlock vault");
        p.dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        p.note("Encrypted copies stay on this device. Originals remain outside the vault. Export your copies before uninstalling. A forgotten password cannot be reset.");
        EditText pass=p.input("Password","");pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText repeat=create?p.input("Confirm password",""):null;
        if(create)repeat.setInputType(pass.getInputType());
        p.action(create?"Create vault":"Unlock",()->{
            if(pass.length()<10||create&&!android.text.TextUtils.equals(pass.getText(),repeat.getText())){a.toast("Use 10 or more characters and matching passwords");return;}
            char[] password=new char[pass.length()];pass.getText().getChars(0,pass.length(),password,0);pass.setText("");
            if(create)repeat.setText("");p.close();
            v.job("Unlocking vault",j->{
                if(create){if(verify.exists())throw new IOException("Vault already created");Files.write(salt.toPath(),SafeStore.random(24));}
                byte[] key=SafeStore.derive(password,Files.readAllBytes(salt.toPath()));
                if(create){
                    File tmp=new File(dir,"setup");
                    SafeStore.seal(null,"Viora",key,tmp,j::tick);Files.move(tmp.toPath(),verify.toPath());
                }
                try{if(!"Viora".equals(SafeStore.read(verify,key,null,j::tick)))throw new IOException();}
                catch(Exception ex){Arrays.fill(key,(byte)0);throw new IOException("Incorrect password or damaged vault");}
                return key;
            },key->{if(a.isFinishing()||!a.foreground){Arrays.fill(key,(byte)0);return;}if(imports!=null)store(dir,key,imports);else showVault(dir,key);});
        });p.show();
    }
    Viora.Panel unlocked;
    void lock(){if(unlocked!=null){unlocked.close();unlocked=null;}}
    void showVault(File dir,byte[] key){
        Viora.Panel p=v.new Panel("Vault");unlocked=p;
        p.dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        p.dialog.setOnDismissListener(d->{Arrays.fill(key,(byte)0);if(unlocked==p)unlocked=null;});
        p.action("Import encrypted copies",()->{p.close();v.pick("Choose files",f->true,true,this::vault);});
        p.note("Tap to export a decrypted copy to Downloads. Hold to remove a vault copy.");
        File[] files=dir.listFiles(f->f.getName().endsWith(".vf"));
        if(files!=null)for(File f:files)try{
            String name=SafeStore.read(f,key,null,n->{});
            android.view.View vaultItem=p.row(name,a.size(f.length()),()->{
                byte[] copy=key.clone();p.close();
                v.job("Exporting",j->{
                    File dest=FileOps.unique(new File(a.storage,"Download"),name);
                    File tmp=new File(dest.getParentFile(),".pixelfiles-"+UUID.randomUUID());
                    try{
                        try(OutputStream out=new FileOutputStream(tmp)){SafeStore.read(f,copy,out,j::tick);}
                        Files.move(tmp.toPath(),dest.toPath());return dest.getPath();
                    }finally{tmp.delete();Arrays.fill(copy,(byte)0);}
                },v::finished);
            });
            vaultItem.setOnLongClickListener(view->{
                a.prompt().setTitle("Remove this encrypted copy?").setMessage("This cannot be undone. Export a copy first if needed.").setNegativeButton("Cancel",null)
                    .setPositiveButton("Remove",(d,k)->{if(f.delete())view.setVisibility(android.view.View.GONE);else a.toast("Could not remove this copy");}).show();
                return true;
            });
        }catch(Exception ex){p.note("Unreadable encrypted item");}
        p.bottom("Lock",p::close);p.show();
    }
    void store(File dir,byte[] key,List<File> files){
        v.job("Encrypting copies",j->{
            try{for(File f:files){
                if(!f.isFile())throw new IOException("Select regular files only");
                j.step(f.getName());String id=UUID.randomUUID().toString();File tmp=new File(dir,id);
                try{SafeStore.seal(f,f.getName(),key,tmp,j::tick);Files.move(tmp.toPath(),new File(dir,id+".vf").toPath());}
                finally{tmp.delete();}
            }return "Encrypted "+files.size()+" copies. Originals are unchanged.";}finally{Arrays.fill(key,(byte)0);}
        },v::finished);
    }
    static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(Character.forDigit((b&255)>>4,16)).append(Character.forDigit(b&15,16));return s.toString();}
    byte[] digest(File f,Viora.Job j)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[131072];int n;while((n=in.read(buf))!=-1){j.tick(n);hash.update(buf,0,n);}}
        return hash.digest();
    }
    void checksum(File f){
        v.job("Computing SHA-256",j->hex(digest(f,j)),hash->{
            Viora.Panel p=v.new Panel("SHA-256");p.note(f.getPath());p.note(hash).setTextIsSelectable(true);
            p.action("Copy checksum",()->v.copy(hash));EditText input=p.input("Expected SHA-256","");
            TextView state=p.note("");v.changed(input,()->{String s=input.getText().toString().trim();state.setText(s.isEmpty()?"":s.equalsIgnoreCase(hash)?"Match":s.length()!=64?"Enter 64 hex characters":"Does not match");});p.show();
        });
    }
    File database(){return new File(a.getFilesDir(),"guard.bin");}
    void menu(){
        Viora.Panel p=v.new Panel("File Guard");
        p.note("Offline, on demand. APKs, executable formats and misleading extensions are flagged for review. A flag is not proof of malware. A scan cannot rule out new threats.");
        p.row("Protection updates",v.updates.summary(),()->{p.close();v.updates.settings();});
        p.row("Scan indexed files","Review file locations before choosing quarantine.",()->{p.close();scan(null);});
        p.row("Scan selected files","Choose which files to check.",()->{p.close();v.pick("Select files",f->true,true,this::scan);});
        p.row("Hash database · "+database().length()/32+" records","Import a trusted, licensed SHA-256 text list. One hash per line. Reimport to update.",()->{
            p.close();v.pick("Import hash database",f->Viora.ext(f).matches("txt|sha256|csv|lst"),false,fs->load(fs.get(0)));
        });
        if(database().exists()){
            p.note("Last import · "+a.date(database().lastModified()));
            p.action("Remove imported hashes",()->a.prompt().setTitle("Remove offline hash list?").setMessage("Type checks remain available. No scanned files will be removed.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,k)->{
                if(database().delete()){p.close();menu();}
            }).show());
        }
        p.row("Quarantine","Restore isolated files to their original folders.",()->{p.close();quarantine();});
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            p.action("Enable scan notifications",()->a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},56));
        p.show();
    }
    void load(File source){
        v.job("Importing hashes",j->{
            if(source.length()>32000000)throw new IOException("Use a list under 32 MB");
            TreeSet<String> hashes=new TreeSet<>();java.util.regex.Pattern format=java.util.regex.Pattern.compile("[0-9a-f]{64}");
            try(BufferedReader reader=new BufferedReader(new FileReader(source))){
                String line;
                while((line=reader.readLine())!=null){
                    j.tick(line.length());String entry=line.trim().toLowerCase(Locale.ROOT);
                    if(entry.startsWith("#")||entry.isEmpty())continue;
                    if(!format.matcher(entry).matches())throw new IOException("Expected one SHA-256 hash per line");
                    hashes.add(entry);if(hashes.size()>160000)throw new IOException("Maximum 160,000 records");
                }
            }
            if(hashes.isEmpty())throw new IOException("Empty database");
            File tmp=new File(a.getFilesDir(),"importing");
            try{
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                    for(String hash:hashes){j.tick(0);for(int i=0;i<64;i+=2)out.write(Integer.parseInt(hash.substring(i,i+2),16));}
                }
                Files.move(tmp.toPath(),database().toPath(),StandardCopyOption.REPLACE_EXISTING);
            }finally{tmp.delete();}
            return hashes.size()+(hashes.size()==1?" record imported":" records imported");
        },v::finished);
    }
    boolean known(byte[] db,byte[] hash){
        int lo=0,hi=db.length/32-1;while(lo<=hi){
            int mid=(lo+hi)>>>1,diff=0;
            for(int i=0;i<32&&diff==0;i++)diff=(hash[i]&255)-(db[mid*32+i]&255);
            if(diff==0)return true;if(diff>0)lo=mid+1;else hi=mid-1;
        }return false;
    }
    void scan(List<File> files){
        List<File> candidates=new ArrayList<>();
        if(files==null){for(MainActivity.Item item:a.index)candidates.add(item.file);}else candidates.addAll(files);
        long[] elapsed={0};int[] skipped={0};
        if(candidates.isEmpty()){a.toast(a.scanning?"Indexing files. Try again shortly.":"No files to scan");return;}
        v.job("File Guard",j->{
            long started=SystemClock.elapsedRealtime();byte[] db=database().exists()?Files.readAllBytes(database().toPath()):new byte[0];
            File feedFile=GuardJob.file(a);
            byte[] feed=feedFile.isFile()?Files.readAllBytes(feedFile.toPath()):new byte[0];
            LinkedHashMap<File,String> flags=new LinkedHashMap<>();int n=0;
            for(File f:candidates){
                j.status="Checking "+(++n)+" / "+candidates.size();j.tick(0);
                if(!f.isFile()||!f.canRead()){skipped[0]++;continue;}
                String name=f.getName().toLowerCase(Locale.ROOT),reason="";
                if(Viora.ext(f).matches("apk|apks|xapk|apkm"))reason="Android installer";
                if(Viora.ext(f).matches("exe|bat|cmd|vbs|scr|msi|ps1|jar|sh|dex"))reason="Executable file";
                if(name.indexOf('\u202e')>=0||name.matches(".*[.](jpg|png|pdf|docx|mp4)[.](exe|apk|scr|js|bat)"))reason="Misleading extension";
                if(db.length+feed.length>0)try{byte[] code=digest(f,j);if(known(db,code))reason="Imported hash match";else if(known(feed,code))reason="ThreatCluster hash match";}catch(InterruptedIOException stop){throw stop;}catch(IOException ex){skipped[0]++;}
                if(!reason.isEmpty())flags.put(f,reason);
            }
            elapsed[0]=SystemClock.elapsedRealtime()-started;return flags;
        },flags->{
            int checked=candidates.size()-skipped[0];
            String summary=checked+" scanned  ·  "+String.format(Locale.getDefault(),"%.2f s",elapsed[0]/1000.)+"  ·  "+skipped[0]+" skipped\n"+
                (flags.isEmpty()?(checked>0?"No known threats detected":"No files checked"):flags.size()+" potential threats");
            if(!flags.isEmpty())notifyFlags(summary,flags.keySet().iterator().next());
            Viora.Panel p=v.new Panel("File Guard");p.note(summary);p.note(database().exists()||GuardJob.file(a).exists()?"Used offline hashes and file type rules.":"Type rules only. No hash database loaded.");
            ArrayList<File> paths=new ArrayList<>(flags.keySet());
            ListView rows=new ListView(a);
            rows.setAdapter(new BaseAdapter(){
                public int getCount(){return paths.size();}
                public File getItem(int i){return paths.get(i);}
                public long getItemId(int i){return i;}
                public android.view.View getView(int i,android.view.View old,android.view.ViewGroup parent){
                    File f=getItem(i);LinearLayout item=a.vertical();a.pad(item,14,14);
                    LinearLayout head=a.horizontal();head.addView(a.new Glyph(a.types[Math.max(0,MainActivity.kind(f,ShareProvider.mime(f)))],a.purple),a.dp(36),a.dp(36));
                    head.addView(a.label(f.getName(),16));item.addView(head);item.addView(a.text(flags.get(f)+"  ·  "+a.size(f.length()),14,a.purple,true));a.gap(item,5);item.addView(a.text(f.getPath(),13,a.sub,false));return item;
                }
            });
            rows.setOnItemClickListener((parent,view,i,rowId)->{
                File f=paths.get(i);
                v.choose(f.getName(),new String[]{"Open location","Quarantine","Delete"},action->{
                if(action==0){p.close();a.openFolder(f.getParentFile());return;}
                if(action==2){a.prompt().setTitle("Move to Recently deleted?").setMessage(f.getPath()).setNegativeButton("Cancel",null).setPositiveButton("Delete",(dialog,key)->{
                    p.close();v.job("Moving to trash",j->{a.trash.add(f);return "Moved to Recently deleted";},v::finished);
                }).show();return;}
                a.prompt().setTitle("Quarantine this file?").setMessage(f.getPath()+"\nMoves into private app storage. Restore before uninstalling.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Quarantine",(d,k)->{
                        p.close();v.job("Quarantine",j->{
                            File dir=privateDir("quarantine");String id=UUID.randomUUID().toString();
                            a.prefs.edit().putString("isolated."+id,f.getPath()).commit();
                            FileOps.place(f,new File(dir,id),true);return "Isolated "+f.getName();
                        },v::finished);
                    }).show();
            });});
            p.scroll.removeView(p.body);
            LinearLayout layout=a.vertical();layout.addView(p.body,new LinearLayout.LayoutParams(-1,-2));layout.addView(rows,new LinearLayout.LayoutParams(-1,0,1));p.content(layout);p.show();
        });
    }
    void notifyFlags(String title,File first){
        NotificationManager manager=a.getSystemService(NotificationManager.class);
        if(!manager.areNotificationsEnabled()||Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        manager.createNotificationChannel(new NotificationChannel("guard","File Guard",NotificationManager.IMPORTANCE_DEFAULT));
        String msg="Review "+first.getPath();
        manager.notify(82,new Notification.Builder(a,"guard").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(msg)
            .setStyle(new Notification.BigTextStyle().bigText(msg)).setVisibility(Notification.VISIBILITY_PRIVATE).build());
    }
    void quarantine(){
        Viora.Panel p=v.new Panel("Quarantine");File[] entries=privateDir("quarantine").listFiles();
        if(entries==null||entries.length==0)p.note("No files isolated");
        if(entries!=null)for(File f:entries){
            String key="isolated."+f.getName();String path=a.prefs.getString(key,null);if(path==null)continue;
            p.row("Restore",path,()->a.prompt().setTitle("Restore this file?").setMessage(path).setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,k)->{
                p.close();v.job("Restoring",j->{File orig=new File(path);File dest=FileOps.unique(orig.getParentFile(),orig.getName());
                FileOps.place(f,dest,true);a.prefs.edit().remove(key).apply();return dest.getPath();},v::finished);
            }).show());
        }p.show();
    }
}
