package com.noir.tvsetup;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.concurrent.*;
import java.util.regex.*;

public final class MainActivity extends Activity {
    private static final String REPO="fear1339/TV";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final int BG=0xff0d1218, CARD=0xff19242e, ACCENT=0xff80e7df, TEXT=0xffe6eef3;
    private LinearLayout root;
    private TextView status, log;
    private EditText ip, port;
    private Button connect, download, local, install, settings, disconnect, auto, restore;
    private CheckBox homeOption, speedOption;
    private String oldHome, backupKey;
    private static final String HOME_PATTERN="[a-zA-Z0-9_.$]+/[a-zA-Z0-9_.$]+";
    private static final String SCALE_PATTERN="null|[0-9]+(\\.[0-9]+)?";
    private final String[] scaleKeys={"window_animation_scale","transition_animation_scale","animator_duration_scale"};
    private String[] oldScales;
    private ProgressBar progress;
    private Adb adb;
    private File apk;
    private String pkg;
    private boolean connected=false,busy=false;
    private int dp(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable shape(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;}
    private TextView label(String t,int size,int color){
        TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));return v;
    }
    private void add(View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(10);root.addView(v,p);}
    private Button button(String t,Runnable action){
        Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setTextColor(TEXT);b.setBackground(shape(CARD));b.setMinHeight(dp(52));b.setOnClickListener(v->action.run());add(b);return b;
    }
    private EditText input(String hint,String value){
        EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setText(value);e.setTextColor(TEXT);e.setHintTextColor(0xff9aaab7);e.setPadding(dp(14),dp(10),dp(14),dp(10));e.setBackground(shape(CARD));add(e);return e;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(24),dp(20),dp(24));scroll.addView(root);setContentView(scroll);
        TextView title=label("N O I R   /   TV SETUP",25,ACCENT);title.setTypeface(null,Typeface.BOLD);add(title);
        add(label("Мастер установки · 1.0.0",15,TEXT));
        status=label("01 / Подготовка телевизора",20,ACCENT);add(status);
        add(label("На TCL: Настройки → Система → Об устройстве → нажмите на номер сборки 7 раз. В параметрах разработчика включите отладку. Телефон и телевизор должны быть в одной доверенной Wi-Fi сети. Разрешите подключение на экране ТВ.",14,TEXT));
        ip=input("IPv4 телевизора, например 192.168.1.40",getPreferences(0).getString("ip",""));
        port=input("Порт ADB","5555");port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        connect=button("01   Подключиться к телевизору",()->connect());
        add(label("02 / Пакет NOIR TV",20,ACCENT));
        add(label("GitHub: "+REPO+" · последний опубликованный релиз с NOIR-TV-*.apk и SHA-256. Можно выбрать APK вручную.",14,TEXT));
        download=button("02   Найти и скачать с GitHub",()->task("Поиск релиза…",()->download()));
        local=button("Выбрать APK с телефона",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,42);});
        homeOption=new CheckBox(this);homeOption.setText("Сделать NOIR TV главным экраном (если поддерживается)");homeOption.setTextColor(TEXT);homeOption.setChecked(true);add(homeOption);
        speedOption=new CheckBox(this);speedOption.setText("Ускорить анимации до 0,5× (необязательно)");speedOption.setTextColor(TEXT);add(speedOption);
        auto=button("02–04   Скачать и настроить автоматически",()->confirmAuto());
        install=button("03   Установить выбранный APK",()->confirmInstall());
        add(label("04 / Завершение",20,ACCENT));
        settings=button("Открыть настройки главного экрана ТВ",()->task("Открытие настроек…",()->{
            String result=adb.shell("am start -a android.settings.HOME_SETTINGS");note(result);
            if(result.contains("Error"))note("На этой прошивке откройте Настройки → Приложения → Приложения по умолчанию на телевизоре.");
            else note("Выберите NOIR TV на телевизоре, если он доступен. Штатный лаунчер не отключается.");
        }));
        restore=button("Восстановить предыдущие настройки",()->task("Восстановление…",()->restoreSettings()));
        disconnect=button("Отключиться от ТВ",()->task("Отключение…",()->{closeAdb();note("Соединение закрыто. При необходимости отключите отладку на телевизоре.");}));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);add(progress);
        log=label("Журнал: готов к работе.",13,TEXT);log.setTextIsSelectable(true);log.setPadding(dp(12),dp(12),dp(12),dp(12));log.setBackground(shape(CARD));add(log);
        refresh();
    }
    private void refresh(){
        connect.setEnabled(!busy&&!connected);download.setEnabled(!busy);local.setEnabled(!busy);
        install.setEnabled(!busy&&connected&&apk!=null);auto.setEnabled(!busy&&connected);restore.setEnabled(!busy&&connected&&(oldHome!=null||oldScales!=null));homeOption.setEnabled(!busy);speedOption.setEnabled(!busy);settings.setEnabled(!busy&&connected);disconnect.setEnabled(!busy&&connected);ip.setEnabled(!busy&&!connected);port.setEnabled(!busy&&!connected);
    }
    private void note(String s){runOnUiThread(()->{if(log.length()>18000)log.setText("");log.append("\n"+s);});}
    private void step(String s){runOnUiThread(()->status.setText(s));}
    private void percent(int n){runOnUiThread(()->progress.setProgress(n));}
    interface Job{void run()throws Exception;}
    private void task(String title,Job job){
        if(busy)return;busy=true;refresh();step(title);percent(0);
        worker.execute(()->{
            try{job.run();step("Готово");percent(100);}
            catch(Exception e){note("Ошибка: "+e.getMessage());step("Требуется действие");if(e instanceof SocketException||e instanceof SocketTimeoutException||e instanceof EOFException){closeAdb();note("Соединение прервано. Подключитесь повторно.");}}
            finally{runOnUiThread(()->{busy=false;refresh();});}
        });
    }
    private static String privateIp(String value)throws Exception{
        if(!value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IOException("Введите IPv4 телевизора");
        for(String p:value.split("\\."))if(Integer.parseInt(p)>255)throw new IOException("Некорректный IPv4");
        InetAddress a=InetAddress.getByName(value);if(!a.isSiteLocalAddress()||a.isLoopbackAddress())throw new IOException("Требуется частный IPv4 домашней сети");
        return a.getHostAddress();
    }
    private void connect(){
        String address=ip.getText().toString().trim(), p=port.getText().toString();
        task("Подключение / разрешите ADB на ТВ",()->{
            closeAdb();String target=privateIp(address);int n=Integer.parseInt(p);if(n<1||n>65535)throw new IOException("Неверный порт");
            Adb candidate=new Adb();
            try{
                candidate.connect(target,n,getFilesDir());
                String model=candidate.shell("getprop ro.product.model");String os=candidate.shell("getprop ro.build.version.release");
                String serial=candidate.shell("getprop ro.serialno");
                if(serial.isEmpty()||serial.equalsIgnoreCase("unknown"))serial=candidate.shell("settings get secure android_id");
                backupKey=null;
                if(serial.matches("[A-Za-z0-9._:-]{4,128}")&&!serial.equals("null")&&!serial.equalsIgnoreCase("unknown")){
                    byte[] digest=MessageDigest.getInstance("SHA-256").digest(Adb.utf(model+"|"+serial));
                    backupKey=android.util.Base64.encodeToString(digest,android.util.Base64.NO_WRAP|android.util.Base64.URL_SAFE);
                }
                loadBackup();
                adb=candidate;connected=true;getPreferences(0).edit().putString("ip",target).apply();
                if(backupKey==null)note("Уникальный идентификатор ТВ недоступен. Изменение HOME и анимаций будет пропущено для сохранения возможности отката.");
                else if(oldHome!=null||oldScales!=null)note("Найдена резервная копия исходных настроек этого ТВ.");
                note("Телевизор: "+model+" · Android "+os);
            }catch(Exception e){candidate.close();throw new IOException("Нет соединения: "+e.getMessage()+". Проверьте IP, ADB, разрешение на экране ТВ и отсутствие изоляции Wi-Fi. Если TCP ADB выключен, может потребоваться однократное включение через ПК.",e);}
        });
    }
    private void loadBackup(){
        oldHome=null;oldScales=null;
        if(backupKey==null)return;
        android.content.SharedPreferences prefs=getSharedPreferences("tv_backups",MODE_PRIVATE);
        String h=prefs.getString(backupKey+".home","");
        if(h.matches(HOME_PATTERN))oldHome=h;
        String scales=prefs.getString(backupKey+".scales","");
        String[] parts=scales.split(",",-1);
        if(parts.length==3&&parts[0].matches(SCALE_PATTERN)&&parts[1].matches(SCALE_PATTERN)&&parts[2].matches(SCALE_PATTERN))oldScales=parts;
    }
    private void saveBackup()throws IOException{
        if(backupKey==null)throw new IOException("Идентификатор телевизора недоступен: резервная копия невозможна");
        android.content.SharedPreferences.Editor e=getSharedPreferences("tv_backups",MODE_PRIVATE).edit();
        if(oldHome==null)e.remove(backupKey+".home");else e.putString(backupKey+".home",oldHome);
        if(oldScales==null)e.remove(backupKey+".scales");else e.putString(backupKey+".scales",String.join(",",oldScales));
        if(!e.commit())throw new IOException("Не удалось сохранить резервную копию");
    }
    private void closeAdb(){if(adb!=null)try{adb.close();}catch(IOException ignored){}adb=null;connected=false;}
    private static HttpURLConnection request(String url)throws Exception{
        if(!url.startsWith("https://"))throw new IOException("Только HTTPS");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","NOIR-TV-Setup/1.0");return c;
    }
    private static String readJson(String url)throws Exception{
        HttpURLConnection c=request(url);
        try{
            if(c.getResponseCode()!=200)throw new IOException("GitHub HTTP "+c.getResponseCode());
            try(InputStream s=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){
                byte[] x=new byte[8192];int n;while((n=s.read(x))!=-1){b.write(x,0,n);if(b.size()>4*1024*1024)throw new IOException("Ответ слишком большой");}
                return b.toString("UTF-8");
            }
        }finally{c.disconnect();}
    }
    private void download()throws Exception{
        JSONArray releases=new JSONArray(readJson("https://api.github.com/repos/"+REPO+"/releases?per_page=30"));
        JSONObject chosen=null;String tag="";
        outer: for(int i=0;i<releases.length();i++){
            JSONObject r=releases.getJSONObject(i);if(r.optBoolean("draft")||r.optBoolean("prerelease"))continue;
            JSONArray assets=r.getJSONArray("assets");
            for(int j=0;j<assets.length();j++){JSONObject a=assets.getJSONObject(j);if(a.optString("name").matches("NOIR-TV-[A-Za-z0-9._-]+\\.apk")){chosen=a;tag=r.optString("tag_name");break outer;}}
        }
        if(chosen==null)throw new IOException("В GitHub пока нет релиза с APK телевизионной оболочки. Выберите локальный APK или опубликуйте NOIR-TV-<версия>.apk.");
        String digest=chosen.optString("digest");
        if(!digest.matches("sha256:[a-fA-F0-9]{64}"))throw new IOException("GitHub не предоставил SHA-256; загрузка остановлена");
        String url=chosen.getString("browser_download_url");
        if(!url.startsWith("https://github.com/"+REPO+"/releases/download/"))throw new IOException("Непредвиденный URL релиза");
        note("Релиз "+tag+" / "+chosen.getString("name"));step("Скачивание и проверка SHA-256");
        HttpURLConnection c=request(url);
        try{
            if(c.getResponseCode()!=200)throw new IOException("Скачивание HTTP "+c.getResponseCode());
            try(InputStream s=c.getInputStream()){acceptApk(s,chosen.optLong("size"),digest.substring(7));}
        }finally{c.disconnect();}
    }
    private void acceptApk(InputStream input,long expected,String hash)throws Exception{
        File tmp=File.createTempFile("noir-",".apk",getCacheDir());
        try{
            MessageDigest d=MessageDigest.getInstance("SHA-256");long count=0;byte[] b=new byte[65536];int n;
            try(OutputStream o=new FileOutputStream(tmp)){while((n=input.read(b))!=-1){count+=n;if(count>512L*1024*1024)throw new IOException("APK превышает 512 МБ");o.write(b,0,n);d.update(b,0,n);if(expected>0)percent((int)Math.min(99,count*100/expected));}}
            if(expected>0&&count!=expected)throw new IOException("Размер APK не совпадает");
            StringBuilder sb=new StringBuilder();for(byte x:d.digest())sb.append(String.format(java.util.Locale.US,"%02x",x&255));
            if(hash!=null&&!hash.equalsIgnoreCase(sb.toString()))throw new IOException("SHA-256 не совпадает");
            PackageInfo info=getPackageManager().getPackageArchiveInfo(tmp.getAbsolutePath(),0);
            if(info==null||info.packageName.equals(getPackageName()))throw new IOException("Это не APK телевизионной оболочки");
            if(apk!=null)apk.delete();apk=tmp;tmp=null;pkg=info.packageName;
            note("Пакет: "+pkg+" / "+info.versionName+"\nSHA-256: "+sb+(hash==null?" (локальный файл, сверка с источником вручную)":" (совпадает с GitHub)"));
        }finally{if(tmp!=null)tmp.delete();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==42&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri uri=data.getData();task("Проверка локального APK",()->{try(InputStream s=getContentResolver().openInputStream(uri)){if(s==null)throw new IOException("Файл недоступен");acceptApk(s,0,null);}});
        }
    }
    private void confirmAuto(){
        final boolean home=homeOption.isChecked(),speed=speedOption.isChecked();
        new AlertDialog.Builder(this).setTitle("Автоматическая настройка")
            .setMessage("Скачать NOIR TV из "+REPO+", проверить SHA-256, установить на подключённый телевизор"+(home?", выбрать главным экраном":"")+(speed?", ускорить анимации":"")+"? Системные приложения не будут отключены.")
            .setNegativeButton("Отмена",null).setPositiveButton("Начать",(d,w)->task("Поиск релиза",()->{download();installSelected(home,speed);})).show();
    }
    private void confirmInstall(){
        if(apk==null||!connected)return;
        final boolean home=homeOption.isChecked(),speed=speedOption.isChecked();
        new AlertDialog.Builder(this).setTitle("Установка на телевизор").setMessage("Установить или обновить "+pkg+" на подключённом ТВ"+(home?", выбрать главным экраном":"")+(speed?", ускорить анимации":"")+"? Системные приложения не будут удалены.")
          .setNegativeButton("Отмена",null).setPositiveButton("Установить",(d,w)->task("Передача APK на ТВ",()->installSelected(home,speed))).show();
    }
    private String resolveHome(String packageName)throws IOException{
        String raw=adb.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"+(packageName==null?"":" -p "+packageName));
        Matcher m=Pattern.compile("(?m)^([a-zA-Z0-9_.$]+/[a-zA-Z0-9_.$]+)\\s*$").matcher(raw);
        String result=null;while(m.find())result=m.group(1);return result;
    }
    private boolean setHome(String component)throws IOException{
        String r=adb.shell("cmd package set-home-activity "+component);note(r);
        String current=resolveHome(null);return component.equals(current);
    }
    private void installSelected(boolean home,boolean speed)throws Exception{
        if(apk==null||adb==null)throw new IOException("Нет APK или соединения");
        if(!pkg.matches("[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+"))throw new IOException("Неожиданное имя пакета");
        String path="/data/local/tmp/noir-setup-"+System.currentTimeMillis()+".apk";
        try{
            step("Передача APK на ТВ");percent(0);
            adb.push(apk,path,n->percent((int)Math.min(90,n*90/apk.length())));
            step("Установка приложения");
            String result=adb.shell("pm install -r "+path);note(result);
            if(!result.matches("(?s).*\\bSuccess\\b.*"))throw new IOException("Телевизор не подтвердил установку");
            if(!adb.shell("pm path "+pkg).startsWith("package:"))throw new IOException("Пакет не найден после установки");
            note("Установка подтверждена.");
        }finally{if(adb!=null)try{adb.shell("rm -f "+path);}catch(Exception ignored){}}
        if((home||speed)&&backupKey==null){
            note("APK установлен. Системные параметры оставлены без изменений: отсутствует идентификатор для надёжного отката.");
            return;
        }
        if(home){
            step("Настройка главного экрана");
            String previous=resolveHome(null),target=resolveHome(pkg);
            if(previous==null||target==null||!target.startsWith(pkg+"/")){
                note("Автоматический выбор HOME недоступен. Используйте кнопку настроек главного экрана.");
            }else if(!target.equals(previous)){
                if(oldHome==null){oldHome=previous;saveBackup();}
                if(setHome(target)){note("NOIR TV выбран главным экраном.");}
                else note("Прошивка не подтвердила выбор HOME. Используйте настройки ТВ.");
            }else note("NOIR TV уже выбран главным экраном.");
        }
        if(speed){
            step("Настройка анимаций");
            if(oldScales==null){
                String[] snapshot=new String[3];
                for(int i=0;i<3;i++){snapshot[i]=adb.shell("settings get global "+scaleKeys[i]);if(!snapshot[i].matches("null|[0-9]+(\\.[0-9]+)?"))throw new IOException("Не удалось сохранить прежние настройки анимаций");}
                oldScales=snapshot;saveBackup();
            }
            for(String key:scaleKeys){adb.shell("settings put global "+key+" 0.5");if(!adb.shell("settings get global "+key).matches("0\\.5(0*)"))throw new IOException("Прошивка не подтвердила изменение "+key);}
            note("Анимации установлены на 0,5×.");
        }
    }
    private void restoreSettings()throws Exception{
        if(oldHome!=null){if(!setHome(oldHome))throw new IOException("Не удалось подтвердить восстановление HOME. Выберите прежний лаунчер в настройках ТВ.");oldHome=null;saveBackup();}
        if(oldScales!=null){for(int i=0;i<3;i++){String value=oldScales[i];adb.shell("null".equals(value)?"settings delete global "+scaleKeys[i]:"settings put global "+scaleKeys[i]+" "+value);if(!value.equals(adb.shell("settings get global "+scaleKeys[i])))throw new IOException("Не удалось подтвердить восстановление "+scaleKeys[i]);}oldScales=null;saveBackup();}
        note("Предыдущие настройки восстановлены. Установленный APK сохранён.");
    }
    @Override protected void onDestroy(){worker.execute(()->closeAdb());worker.shutdown();super.onDestroy();}
}
