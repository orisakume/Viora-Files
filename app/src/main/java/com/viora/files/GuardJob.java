package com.viora.files;

import android.app.job.*;
import android.content.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class GuardJob extends JobService {
    static final String URL_TEXT="https://raw.githubusercontent.com/Jam0k/Public-Feeds-IOCs/main/feeds/full/hashes.txt";
    static final int ID=74;
    static final AtomicInteger generation=new AtomicInteger();
    static final Object lock=new Object();
    static final Object downloadLock=new Object();
    static SharedPreferences prefs(Context context){return context.getSharedPreferences("prefs",0);}
    static File file(Context context){return new File(context.getFilesDir(),"threatcluster.bin");}
    static boolean daily(Context c){return prefs(c).getBoolean("guardDaily",false);}
    static void schedule(Context c,boolean enable){
        synchronized(lock){
            generation.incrementAndGet();
            JobScheduler system=c.getSystemService(JobScheduler.class);
            prefs(c).edit().putBoolean("guardDaily",enable).apply();
            if(!enable){system.cancel(ID);return;}
            int result=system.schedule(new JobInfo.Builder(ID,new ComponentName(c,GuardJob.class))
                .setPeriodic(24L*3600000,4L*3600000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true).build());
            if(result!=JobScheduler.RESULT_SUCCESS)prefs(c).edit().putBoolean("guardDaily",false).apply();
        }
    }
    static int download(Context context,int ticket,boolean background,Viora.Job progress)throws Exception{
        synchronized(downloadLock){
            if(ticket!=generation.get()||background&&!daily(context))throw new InterruptedIOException("Updates paused");
            HttpsURLConnection conn=(HttpsURLConnection)new URL(URL_TEXT).openConnection();
            conn.setConnectTimeout(12000);conn.setReadTimeout(18000);
            conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
            conn.setRequestProperty("Accept-Encoding","identity");
            conn.setRequestProperty("User-Agent","VioraFiles/1.2 FileGuard");
            File tmp=File.createTempFile("rules-",".part",context.getFilesDir());
            try{
                if(conn.getResponseCode()!=200)throw new IOException("Feed unavailable · HTTP "+conn.getResponseCode());
                int expected=conn.getContentLength();
                if(expected>24000000)throw new IOException("Unexpected feed size");
                TreeSet<String> hashes=new TreeSet<>();
                java.util.regex.Pattern valid=java.util.regex.Pattern.compile("[0-9a-f]{64}");
                long bytes=0;String stamp=null;
                try(BufferedInputStream in=new BufferedInputStream(conn.getInputStream())){
                    ByteArrayOutputStream line=new ByteArrayOutputStream();int b;
                    while((b=in.read())>=0){
                        if(++bytes>24000000||line.size()>4096)throw new IOException("Invalid feed size");
                        if(b!=10){line.write(b);continue;}
                        if(ticket!=generation.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Update stopped");
                        if(progress!=null)progress.tick(line.size()+1);
                        String text=line.toString("UTF-8").trim();line.reset();
                        if(text.startsWith("# Generated:"))stamp=text.substring(12).trim();
                        if(text.isEmpty()||text.startsWith("#"))continue;
                        String lower=text.toLowerCase(Locale.ROOT);
                        if(valid.matcher(lower).matches())hashes.add(lower);
                        else if(!lower.matches("[0-9a-f]{32}|[0-9a-f]{40}"))throw new IOException("Unexpected data in feed");
                        if(hashes.size()>160000)throw new IOException("Feed exceeds storage limit");
                    }
                    if(line.size()!=0||expected>=0&&bytes!=expected||hashes.size()<100||stamp==null)throw new IOException("Incomplete hash list");
                }
                try(FileOutputStream fos=new FileOutputStream(tmp);BufferedOutputStream out=new BufferedOutputStream(fos)){
                    for(String hash:hashes)for(int n=0;n<64;n+=2)out.write(Character.digit(hash.charAt(n),16)*16+Character.digit(hash.charAt(n+1),16));
                    out.flush();fos.getFD().sync();
                }
                synchronized(lock){
                    if(generation.get()!=ticket||background&&!daily(context)||progress!=null&&progress.canceled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Update stopped");
                    if(stamp.compareTo(prefs(context).getString("guardFeedDate",""))<0)throw new IOException("Feed predates current list");
                    Files.move(tmp.toPath(),file(context).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                    prefs(context).edit().putString("guardFeedDate",stamp).putLong("guardLast",System.currentTimeMillis()).remove("guardError").apply();
                }
                return hashes.size();
            }finally{conn.disconnect();tmp.delete();}
        }
    }
    private volatile Thread task;
    public boolean onStartJob(JobParameters params){
        if(!daily(this))return false;
        final int ticket=generation.get();
        task=new Thread(()->{
            boolean retry=false;
            try{download(this,ticket,true,null);}
            catch(Exception failure){retry=true;if(ticket==generation.get())prefs(this).edit().putBoolean("guardError",true).apply();}
            if(!Thread.currentThread().isInterrupted()&&task==Thread.currentThread())jobFinished(params,retry);
        },"FileGuardUpdate");task.start();return true;
    }
    public boolean onStopJob(JobParameters params){
        Thread current=task;task=null;if(current!=null)current.interrupt();return daily(this);
    }
}
