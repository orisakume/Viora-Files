package com.viora.files;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;
public class ShareProvider extends ContentProvider {
 static final Map<String,File> files=Collections.synchronizedMap(new LinkedHashMap<String,File>(){protected boolean removeEldestEntry(Map.Entry<String,File> e){return size()>512;}});
 static Uri uri(File f){String id=UUID.randomUUID().toString();files.put(id,f);return Uri.parse("content://com.viora.files.files/"+id+"/"+Uri.encode(f.getName()));}
 static String mime(File f){String n=f.getName();int i=n.lastIndexOf('.');String ext=i>=0?n.substring(i+1).toLowerCase(Locale.ROOT):"";String m=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);if(m==null&&ext.equals("apk"))m="application/vnd.android.package-archive";if(m==null&&ext.equals("zip"))m="application/zip";return m==null?"application/octet-stream":m;}
 private File file(Uri u){return u.getPathSegments().isEmpty()?null:files.get(u.getPathSegments().get(0));}
 public boolean onCreate(){return true;}public String getType(Uri u){File f=file(u);return f==null?"application/octet-stream":mime(f);}
 public Cursor query(Uri u,String[] proj,String sel,String[] args,String sort){File f=file(u);String[] cols=proj==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:proj;MatrixCursor c=new MatrixCursor(cols);if(f!=null){Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++)row[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?f.getName():OpenableColumns.SIZE.equals(cols[i])?f.length():null;c.addRow(row);}return c;}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{File f=file(u);if(f==null||!"r".equals(mode)||!f.isFile())throw new FileNotFoundException();return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
