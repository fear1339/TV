package com.noir.tvsetup;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.security.spec.*;
import java.security.interfaces.*;
import java.math.BigInteger;
import java.util.Arrays;
import javax.crypto.Cipher;
import android.util.Base64;

final class Adb implements Closeable {
    private static int cmd(String s) { return s.charAt(0)|(s.charAt(1)<<8)|(s.charAt(2)<<16)|(s.charAt(3)<<24); }
    private static final int CNXN=cmd("CNXN"), AUTH=cmd("AUTH"), OPEN=cmd("OPEN"), OKAY=cmd("OKAY"), WRTE=cmd("WRTE"), CLSE=cmd("CLSE"), STLS=cmd("STLS");
    private final Socket socket=new Socket();
    private DataInputStream in;
    private OutputStream out;
    private int next=1, max=4096;
    static final class Packet {
        int c,a,b; byte[] data;
        Packet(int c,int a,int b,byte[] data){this.c=c;this.a=a;this.b=b;this.data=data;}
    }
    static byte[] utf(String s){return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);}
    static ByteBuffer le(int size){return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);}
    private static byte[] little(BigInteger b,int n){
        byte[] big=b.toByteArray(), small=new byte[n];
        for(int i=0;i<Math.min(n,big.length);i++)small[i]=big[big.length-1-i];
        return small;
    }
    static KeyPair keys(File dir) throws Exception {
        File priv=new File(dir,"adb.pk8"), pub=new File(dir,"adb.pub");
        KeyFactory f=KeyFactory.getInstance("RSA");
        if(priv.exists()&&pub.exists()){
            return new KeyPair(f.generatePublic(new X509EncodedKeySpec(readFile(pub))),f.generatePrivate(new PKCS8EncodedKeySpec(readFile(priv))));
        }
        KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);
        KeyPair k=gen.generateKeyPair();
        try(FileOutputStream s=new FileOutputStream(priv)){s.write(k.getPrivate().getEncoded());}
        try(FileOutputStream s=new FileOutputStream(pub)){s.write(k.getPublic().getEncoded());}
        return k;
    }
    private static byte[] readFile(File f)throws IOException{
        try(InputStream s=new FileInputStream(f);ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] x=new byte[4096];int n;while((n=s.read(x))!=-1)b.write(x,0,n);return b.toByteArray();}
    }
    private static byte[] publicKey(KeyPair k){
        RSAPublicKey p=(RSAPublicKey)k.getPublic();BigInteger n=p.getModulus(), r=BigInteger.ONE.shiftLeft(32);
        int n0=n.modInverse(r).negate().mod(r).intValue();
        byte[] b=le(524).putInt(64).putInt(n0).put(little(n,256)).put(little(BigInteger.ONE.shiftLeft(4096).mod(n),256)).putInt(p.getPublicExponent().intValue()).array();
        return utf(Base64.encodeToString(b,Base64.NO_WRAP)+" noir-tv-setup@android\0");
    }
    private static byte[] sign(KeyPair k,byte[] token)throws Exception{
        if(token.length!=20)throw new IOException("Unexpected ADB token");
        byte[] prefix={0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14};
        Cipher c=Cipher.getInstance("RSA/ECB/PKCS1Padding");c.init(Cipher.ENCRYPT_MODE,k.getPrivate());
        return c.doFinal(le(35).put(prefix).put(token).array());
    }
    private void send(int c,int a,int b,byte[] d)throws IOException{
        int sum=0;for(byte x:d)sum+=x&255;
        out.write(le(24).putInt(c).putInt(a).putInt(b).putInt(d.length).putInt(sum).putInt(c^(-1)).array());out.write(d);out.flush();
    }
    private Packet read()throws IOException{
        byte[] h=new byte[24];in.readFully(h);ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        int c=b.getInt(),a=b.getInt(),arg=b.getInt(),n=b.getInt(),sum=b.getInt(),magic=b.getInt();
        if(magic!=(c^(-1))||n<0||n>1024*1024)throw new IOException("Invalid ADB packet");
        byte[] d=new byte[n];in.readFully(d);
        int actual=0;for(byte x:d)actual+=x&255;
        if(actual!=sum)throw new IOException("ADB checksum mismatch");
        return new Packet(c,a,arg,d);
    }
    void connect(String ip,int port,File dir)throws Exception{
        socket.connect(new InetSocketAddress(ip,port),5000);socket.setSoTimeout(120000);
        in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));out=new BufferedOutputStream(socket.getOutputStream());
        KeyPair k=keys(dir);send(CNXN,0x01000000,4096,utf("host::\0"));
        int attempt=0;
        for(int i=0;i<5;i++){
            Packet p=read();
            if(p.c==CNXN){if(attempt==0)throw new IOException("ADB without RSA authentication is not supported");max=Math.min(4096,p.b);if(max<1024)throw new IOException("Invalid max packet");socket.setSoTimeout(45000);return;}
            if(p.c==STLS)throw new IOException("TV requires TLS pairing; classic ADB is not available");
            if(p.c!=AUTH||p.a!=1)throw new IOException("ADB handshake rejected");
            if(attempt==0)send(AUTH,2,0,sign(k,p.data));
            else if(attempt==1)send(AUTH,3,0,publicKey(k));
            else throw new IOException("ADB authorization refused");
            attempt++;
        }
        throw new IOException("ADB authorization failed");
    }
    private final class Stream implements Closeable {
        final int local,remote; boolean closed,closing;
        Stream(String service)throws IOException{this(service,null);}
        Stream(String service,ApprovedApk approved)throws IOException{
            if(service.startsWith("shell:"))SafetyPolicy.requireReadOnly(service.substring(6));
            else if(approved==null||!service.equals(SafetyPolicy.installService(approved.file.length(),true)))throw new SecurityException("ADB service denied");
            local=next++;send(OPEN,local,0,utf(service+"\0"));Packet p=read();
            if(p.c!=OKAY||p.b!=local)throw new IOException("ADB service rejected: "+service);
            remote=p.a;
        }
        Packet incoming()throws IOException{
            Packet p=read();
            if(p.b!=local||p.a!=remote)throw new IOException("Unexpected ADB stream");
            if(p.c==WRTE)send(OKAY,local,remote,new byte[0]);
            if(p.c==CLSE){closed=true;if(!closing)send(CLSE,local,remote,new byte[0]);}
            return p;
        }
        final ByteArrayOutputStream response=new ByteArrayOutputStream();
        void collect(Packet p)throws IOException{
            if(p.c==WRTE){response.write(p.data);if(response.size()>65536)throw new IOException("Install output too large");}
        }
        void write(byte[] bytes,int count)throws IOException{
            for(int i=0;i<count;i+=max){
                send(WRTE,local,remote,Arrays.copyOfRange(bytes,i,Math.min(i+max,count)));
                while(true){Packet p=incoming();if(p.c==OKAY)break;collect(p);if(p.c==CLSE)throw new IOException("Install stream closed early");}
            }
        }
        @Override public void close()throws IOException{
            if(!closed){closing=true;send(CLSE,local,remote,new byte[0]);while(!closed){Packet p=incoming();if(p.c!=WRTE&&p.c!=CLSE&&p.c!=OKAY)throw new IOException("Unexpected ADB close");}}
        }
    }
    String shell(String command)throws IOException{
        SafetyPolicy.requireReadOnly(command);
        try(Stream s=new Stream("shell:"+command);ByteArrayOutputStream b=new ByteArrayOutputStream()){
            while(!s.closed){Packet p=s.incoming();if(p.c==WRTE)b.write(p.data);if(b.size()>1024*1024)throw new IOException("Output too large");}
            return b.toString("UTF-8").trim();
        }
    }
    String installFresh(ApprovedApk approved,java.util.function.LongConsumer progress)throws Exception{
        approved.verifyUnchanged();
        if(!approved.fingerprint.equals(shell("getprop ro.build.fingerprint")))throw new SecurityException("Firmware changed");
        if(!"0".equals(shell("am get-current-user")))throw new SecurityException("Only owner user 0 is supported");
        if(!"true".equals(shell("pm has-feature android.software.leanback")))throw new SecurityException("Not Android TV");
        String all=shell("pm list packages -u"),system=shell("pm list packages -s -u");
        if(!all.startsWith("package:")||!system.startsWith("package:"))throw new IOException("Package list unavailable");
        if(SafetyPolicy.exactPackage(all,approved.packageName)||SafetyPolicy.exactPackage(system,approved.packageName))throw new SecurityException("Existing packages will not be overwritten");
        long size=approved.file.length();
        String service=SafetyPolicy.installService(size,true);
        try(Stream stream=new Stream(service,approved);InputStream file=new FileInputStream(approved.file)){
            byte[] buf=new byte[32768];int n;long sent=0;
            while((n=file.read(buf))!=-1){if(sent+n>size)throw new IOException("APK changed");stream.write(buf,n);sent+=n;progress.accept(sent);}
            if(sent!=size)throw new IOException("APK size changed");
            while(!stream.closed)stream.collect(stream.incoming());
            String result=stream.response.toString("UTF-8").trim();
            if(!"Success".equals(result))throw new IOException("Package manager: "+result);
        }
        if(!SafetyPolicy.exactPackage(shell("pm list packages -u"),approved.packageName))throw new IOException("Installation not confirmed");
        return "Success";
    }
    @Override public void close()throws IOException{socket.close();}
}
