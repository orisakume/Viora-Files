package com.viora.files;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import java.io.File;

final class Updates {
    static final String OFFICE="com.collabora.libreoffice";
    final Viora v;final MainActivity a;
    Updates(Viora tools){v=tools;a=v.a;}
    boolean installed(){
        try{a.getPackageManager().getApplicationInfo(OFFICE,0);return true;}
        catch(PackageManager.NameNotFoundException e){return false;}
    }
    void office(){
        if(installed()){manageOffice();return;}
        a.prompt().setTitle("Allow internet access for Office?")
          .setMessage("Open Google Play to download Collabora Office? Play handles installation and shows its size. Viora sends no documents to the store. Offline text previews remain available without it.")
          .setNegativeButton("Cancel",null).setPositiveButton("Open Google Play",(d,k)->{
              try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+OFFICE)).setPackage("com.android.vending"));}
              catch(ActivityNotFoundException e){a.toast("Google Play is unavailable");}
          }).show();
    }
    void manageOffice(){
        a.prompt().setTitle("Manage Collabora Office").setMessage("Android will open its app settings. Choose Uninstall there to free space. This removes the separate Office app for all uses on this profile.")
            .setNegativeButton("Cancel",null).setPositiveButton("App settings",(d,k)->{
                try{a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+OFFICE)));}
                catch(ActivityNotFoundException ex){a.toast("App settings unavailable");}
            }).show();
    }
    String summary(){
        File f=GuardJob.file(a);
        return (GuardJob.daily(a)?"Daily updates on":"Daily updates off")+" · "+(f.exists()?f.length()/32+" hashes · "+a.size(f.length()):"No download");
    }
    void settings(){
        Viora.Panel p=v.new Panel("Downloads & updates");
        p.note("Office documents");
        p.row("Built-in previews","Offline text and basic cell values for DOC, DOCX, XLS, XLSX, PPT and PPTX. Included in Viora.",null);
        boolean office=installed();
        p.row(office?"Manage or remove Office":"Download full Office viewer",office?"Collabora Office · installed separately":"Optional companion app from Google Play. Open complex layouts locally after installation.",()->{p.close();office();});
        p.note("File Guard");
        p.row("ThreatCluster · SHA-256",summary(),null);
        p.note("Updates fetch only a public file-hash list from GitHub. Scans run locally on demand. No files, filenames or device hashes are uploaded. A match is a reason to review a file, not proof of malware.");
        if(GuardJob.file(a).exists())p.note("Feed date · "+a.prefs.getString("guardFeedDate","Unknown")+"\nLast successful check · "+a.date(a.prefs.getLong("guardLast",0)));
        if(a.prefs.getBoolean("guardError",false))p.note("Last check failed. Previous data is still available.");
        if(GuardJob.daily(a)){
            p.action("Update now",()->{p.close();fetch();});
            p.action("Turn off daily updates",()->{GuardJob.schedule(a,false);p.close();settings();});
        }else{
            p.action("Enable daily updates",()->consent(p,true));
            p.action("Download once",()->consent(p,false));
        }
        if(GuardJob.file(a).exists())p.action("Remove downloaded database",()->a.prompt().setTitle("Remove downloaded hashes?")
            .setMessage("Daily updates will stop. Imported lists and your files will be kept.").setNegativeButton("Cancel",null)
            .setPositiveButton("Remove",(d,k)->{
                GuardJob.schedule(a,false);
                if(GuardJob.file(a).delete())a.prefs.edit().remove("guardLast").remove("guardFeedDate").remove("guardError").apply();
                else a.toast("Could not remove the database");
                p.close();settings();
            }).show());
        p.note("Source · ThreatCluster Public Feeds · github.com/Jam0k/Public-Feeds-IOCs");
        p.show();
    }
    void consent(Viora.Panel p,boolean daily){
        a.prompt().setTitle("Allow internet access?")
          .setMessage("Download the public ThreatCluster hash list from GitHub "+(daily?"now and about once a day while connected? Android schedules the exact time.":"once?")+" Mobile data may be used. Your files and hashes stay on this device.")
          .setNegativeButton("Cancel",null).setPositiveButton(daily?"Allow daily":"Allow once",(d,k)->{
              p.close();if(daily)GuardJob.schedule(a,true);fetch();
          }).show();
    }
    void fetch(){
        int ticket=GuardJob.generation.get();
        v.job("Updating File Guard",j->{
            try{return GuardJob.download(a,ticket,false,j);}
            catch(Exception e){if(!j.canceled)a.prefs.edit().putBoolean("guardError",true).apply();throw e;}
        },count->{a.toast(count+" offline hashes ready");settings();});
    }
}
