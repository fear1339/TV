package com.noir.tvsetup;

import android.content.Context;
import android.net.nsd.*;
import android.os.*;
import java.net.*;
import java.util.*;

final class TvDiscovery {
    interface Callback {void done(List<Device> devices,String message);}
    static final class Device {
        final String name,ip; final int port;
        Device(String n,String i,int p){name=n;ip=i;port=p;}
        @Override public String toString(){return name+" — "+ip+":"+port;}
    }
    private final NsdManager nsd;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,Device> results=new LinkedHashMap<>();
    private final ArrayDeque<NsdServiceInfo> queue=new ArrayDeque<>();
    private NsdManager.DiscoveryListener listener;
    private Callback callback;
    private boolean running,resolving;
    private int phase;
    TvDiscovery(Context context){nsd=(NsdManager)context.getSystemService(Context.NSD_SERVICE);}
    void start(Callback cb){
        if(running)return;running=true;phase=0;callback=cb;results.clear();queue.clear();
        if(nsd==null){finish("Поиск недоступен. Введите IP вручную.");return;}
        discover("_adb._tcp.");
    }
    private void discover(String type){
        if(!running)return;
        final NsdManager.DiscoveryListener current=new NsdManager.DiscoveryListener(){
            @Override public void onDiscoveryStarted(String t){}
            @Override public void onServiceFound(NsdServiceInfo s){main.post(()->{if(running&&listener==this){queue.add(s);resolveNext();}});}
            @Override public void onServiceLost(NsdServiceInfo s){}
            @Override public void onDiscoveryStopped(String t){}
            @Override public void onStartDiscoveryFailed(String t,int code){main.post(()->{if(running&&listener==this)next();});}
            @Override public void onStopDiscoveryFailed(String t,int code){}
        };
        listener=current;
        try{nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,current);}
        catch(Exception e){next();return;}
        main.postDelayed(()->{if(running&&listener==current)next();},6500);
    }
    private void resolveNext(){
        if(!running||resolving||queue.isEmpty())return;
        NsdServiceInfo s=queue.removeFirst();resolving=true;
        try{nsd.resolveService(s,new NsdManager.ResolveListener(){
            @Override public void onResolveFailed(NsdServiceInfo info,int error){main.post(()->{resolving=false;resolveNext();});}
            @Override public void onServiceResolved(NsdServiceInfo info){main.post(()->{
                if(running){
                    InetAddress a=info.getHost();if(a instanceof Inet4Address&&a.isSiteLocalAddress()&&!a.isLoopbackAddress()){
                        String ip=a.getHostAddress();int port=info.getServiceType().startsWith("_adb.")?info.getPort():5555;
                        if(port>0&&port<=65535){Device d=new Device(info.getServiceName(),ip,port);results.put(ip+":"+port,d);}
                    }
                }
                resolving=false;resolveNext();
            });}
        });}catch(Exception e){resolving=false;resolveNext();}
    }
    private void stopListener(){
        NsdManager.DiscoveryListener l=listener;listener=null;
        if(l!=null)try{nsd.stopServiceDiscovery(l);}catch(Exception ignored){}
    }
    private void next(){
        stopListener();
        if(phase++==0){main.postDelayed(()->{if(running)discover("_androidtvremote2._tcp.");},500);}
        else finish(results.isEmpty()?"Телевизоры не обнаружены. Введите IP из настроек ТВ вручную.":"Выберите свой телевизор. Обнаружение не подтверждает наличие ADB.");
    }
    private void finish(String message){
        running=false;stopListener();queue.clear();
        Callback c=callback;callback=null;
        if(c!=null)c.done(new ArrayList<>(results.values()),message);
    }
    void cancel(){running=false;stopListener();callback=null;queue.clear();}
}
