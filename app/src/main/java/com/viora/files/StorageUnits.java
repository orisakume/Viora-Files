package com.viora.files;

import java.math.BigDecimal;
import java.util.Locale;

final class StorageUnits {
    static final long KB=1000L, MB=1000*KB, GB=1000*MB;
    private static final String[] UNITS={"B","KB","MB","GB","TB","PB","EB"};

    static String format(long bytes){
        if(bytes<KB)return bytes+" B";
        int index=0;
        double value=bytes;
        while(value>=999.95 && index<UNITS.length-1){
            value/=1000;
            index++;
        }
        return String.format(Locale.US,"%.1f",value).replaceFirst("\\.0$","")+" "+UNITS[index];
    }

    static long target(String raw,boolean megabytes){
        BigDecimal bytes=new BigDecimal(raw).movePointRight(megabytes?6:3);
        if(bytes.compareTo(BigDecimal.ONE)<0 || bytes.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE))>0)
            throw new IllegalArgumentException();
        return bytes.longValue();
    }

    static int bucket(long bytes){
        return bytes>=100*MB?0:bytes>=10*MB?1:bytes>=MB?2:bytes>=100*KB?3:4;
    }

    static long capacity(long reported,long filesystem,boolean samsung){
        // Some Samsung builds return the marketed tier in GiB units.
        if(samsung && reported>=(8L<<30) && Long.bitCount(reported)==1){
            long decimal=(reported>>>30)*GB;
            if(decimal>=filesystem)return decimal;
        }
        return reported>0?reported:filesystem;
    }

    static long used(long total,long available){
        return Math.max(0,total-Math.max(0,available));
    }

    static double fraction(long part,long total){
        return total<=0?0:Math.min(1,Math.max(0,(double)part/total));
    }
}
