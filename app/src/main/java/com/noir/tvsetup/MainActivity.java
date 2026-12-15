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
    private Button connect, download, local, disconnect, diagnose, scan, install, update, reportButton;
    private TvDiscovery discovery;
    private ApprovedApk approved;
    private String fingerprint, model, diagnosticReport="";
    private int tvSdk;
    private boolean diagnosed=false;
    private ProgressBar progress;
    private Adb adb;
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
        add(label("Мастер настройки · 1.1.0",15,TEXT));
        add(label("БЕЗОПАСНАЯ УСТАНОВКА · штатная оболочка и прошивка остаются нетронутыми.",16,ACCENT));
        status=label("01 / Подготовка телевизора",20,ACCENT);add(status);
        discovery=new TvDiscovery(this);
        scan=button("Найти телевизор в Wi-Fi",()->scan());
        add(label("Телефон и ТВ должны быть в одной домашней сети. Найдите телевизор или введите IP вручную.",14,TEXT));
        button("Как включить отладку на телевизоре?",()->help());
        ip=input("IPv4 телевизора, например 192.168.1.40",getPreferences(0).getString("ip",""));
        port=input("Порт ADB","5555");port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        connect=button("01   Подключиться к телевизору",()->connect());
        diagnose=button("02   Проверить состояние телевизора",()->task("Диагностика (только чтение)…",()->diagnose()));
        add(label("03 / Проверка пакета NOIR TV",20,ACCENT));
        add(label("GitHub: "+REPO+" · сверка APK, подписи и точной прошивки с проверенным профилем. Если профиля нет, установка остановится.",14,TEXT));
        download=button("03   Проверить APK с GitHub",()->task("Поиск релиза…",()->download()));
        local=button("Выбрать APK с телефона",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,42);});
        add(label("04 / Установка и проверка",20,ACCENT));
        install=button("Установить проверенный NOIR TV",()->confirmInstall());
        add(label("Установка только нового обычного приложения. Штатный HOME не изменяется. Если APK уже установлен, мастер не перезаписывает его.",14,TEXT));
        button("Как проверить запуск и вернуться назад",()->recovery());
        add(label("05 / Сервис",20,ACCENT));
        reportButton=button("Поделиться отчётом диагностики",()->shareReport());
        update=button("Проверить обновление установщика",()->task("Проверка обновлений…",()->checkUpdate()));
        disconnect=button("Отключиться от ТВ",()->task("Отключение…",()->{closeAdb();note("Соединение закрыто. При необходимости отключите отладку на телевизоре.");}));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);add(progress);
        log=label("Журнал: готов к работе.",13,TEXT);log.setTextIsSelectable(true);log.setPadding(dp(12),dp(12),dp(12),dp(12));log.setBackground(shape(CARD));add(log);
        diagnosticReport=getSharedPreferences("diagnostics",MODE_PRIVATE).getString("last","");
        refresh();
    }
    private void refresh(){
        connect.setEnabled(!busy&&!connected);scan.setEnabled(!busy&&!connected);download.setEnabled(!busy&&diagnosed);local.setEnabled(!busy&&diagnosed);
        install.setEnabled(!busy&&connected&&diagnosed&&approved!=null);reportButton.setEnabled(!busy&&!diagnosticReport.isEmpty());update.setEnabled(!busy);
        diagnose.setEnabled(!busy&&connected);disconnect.setEnabled(!busy&&connected);ip.setEnabled(!busy&&!connected);port.setEnabled(!busy&&!connected);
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
                model=candidate.shell("getprop ro.product.model");String os=candidate.shell("getprop ro.build.version.release");
                String tv=candidate.shell("pm has-feature android.software.leanback");
                if(!"true".equals(tv))throw new IOException("Не подтверждён Android TV / Google TV");
                fingerprint=candidate.shell("getprop ro.build.fingerprint");tvSdk=Integer.parseInt(candidate.shell("getprop ro.build.version.sdk"));
                adb=candidate;connected=true;getPreferences(0).edit().putString("ip",target).apply();
                note("Телевизор: "+model+" · Android "+os);
                note("ADB подключён. Никакие настройки телевизора не изменены.");
                diagnose();
            }catch(Exception e){candidate.close();closeAdb();throw new IOException("Нет соединения: "+e.getMessage()+". Проверьте IP, ADB, разрешение на экране ТВ и отсутствие изоляции Wi-Fi. Если TCP ADB выключен, может потребоваться однократное включение через ПК.",e);}
        });
    }
    private void diagnose()throws IOException{
        if(adb==null)throw new IOException("Нет соединения");
        String[] commands={"getprop ro.product.manufacturer","getprop ro.product.model","getprop ro.build.version.release","getprop ro.build.fingerprint","getprop ro.build.characteristics","pm has-feature android.software.leanback","cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME","df -k /data","settings get global window_animation_scale","settings get global transition_animation_scale","settings get global animator_duration_scale"};
        String[] names={"Производитель","Модель","Android","Сборка прошивки","Тип устройства","Android TV","Текущий главный экран","Свободное место /data (КБ)","Анимация окон","Анимация переходов","Длительность анимаций"};
        diagnosed=false;
        StringBuilder report=new StringBuilder("NOIR TV Setup 1.1.0 / диагностика\n");
        for(int i=0;i<commands.length;i++){String line=names[i]+": "+adb.shell(commands[i]);note(line);report.append(line).append('\n');percent((i+1)*100/commands.length);}
        diagnosticReport=report.toString();
        if(!getSharedPreferences("diagnostics",MODE_PRIVATE).edit().putString("last",diagnosticReport).commit())throw new IOException("Не удалось сохранить отчёт");
        diagnosed=true;
        note("Диагностика завершена. Штатный HOME и параметры записаны в отчёт, изменения не выполнялись.");
    }
    private void clearApproved(){if(approved!=null)approved.file.delete();approved=null;}
    private void closeAdb(){if(adb!=null)try{adb.close();}catch(IOException ignored){}adb=null;connected=false;diagnosed=false;clearApproved();}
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
        clearApproved();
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
        clearApproved();
        File tmp=File.createTempFile("noir-",".apk",getCacheDir());
        try{
            MessageDigest d=MessageDigest.getInstance("SHA-256");long count=0;byte[] b=new byte[65536];int n;
            try(OutputStream o=new FileOutputStream(tmp)){while((n=input.read(b))!=-1){count+=n;if(count>SafetyPolicy.MAX_APK)throw new IOException("APK превышает 128 МБ");o.write(b,0,n);d.update(b,0,n);if(expected>0)percent((int)Math.min(99,count*100/expected));}}
            if(expected>0&&count!=expected)throw new IOException("Размер APK не совпадает");
            StringBuilder sb=new StringBuilder();for(byte x:d.digest())sb.append(String.format(java.util.Locale.US,"%02x",x&255));
            if(hash!=null&&!hash.equalsIgnoreCase(sb.toString()))throw new IOException("SHA-256 не совпадает");
            PackageInfo info=getPackageManager().getPackageArchiveInfo(tmp.getAbsolutePath(),PackageManager.GET_SIGNATURES);
            if(info==null||info.packageName.equals(getPackageName()))throw new IOException("Это не APK телевизионной оболочки");
            if(info.signatures==null||info.signatures.length==0)throw new IOException("Сертификат APK не найден");
            note("Пакет: "+info.packageName+" / "+info.versionName+"\nSHA-256: "+sb+(hash==null?" (локальный файл, источник не подтверждён)":" (совпадает с GitHub)"));
            for(android.content.pm.Signature signature:info.signatures){
                byte[] cert=MessageDigest.getInstance("SHA-256").digest(signature.toByteArray());
                StringBuilder hex=new StringBuilder();for(byte x:cert)hex.append(String.format(java.util.Locale.US,"%02x",x&255));
                note("SHA-256 сертификата: "+hex);
            }
            approved=ApprovedApk.verify(this,tmp,fingerprint,tvSdk);
            tmp=null;
            note("APK и точная прошивка соответствуют встроенному проверенному профилю. Теперь доступна отдельная кнопка установки.");
        }finally{if(tmp!=null)tmp.delete();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==42&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri uri=data.getData();task("Проверка локального APK",()->{try(InputStream s=getContentResolver().openInputStream(uri)){if(s==null)throw new IOException("Файл недоступен");acceptApk(s,0,null);}});
        }
    }
    private void scan(){
        if(busy)return;busy=true;refresh();step("Поиск телевизоров в домашней сети…");
        discovery.start((devices,message)->{
            busy=false;refresh();note(message);step("Выберите телевизор");
            if(devices.isEmpty())return;
            String[] options=new String[devices.size()];for(int i=0;i<options.length;i++)options[i]=devices.get(i).toString();
            new AlertDialog.Builder(this).setTitle("Телевизоры в сети").setItems(options,(dialog,which)->{
                TvDiscovery.Device d=devices.get(which);ip.setText(d.ip);port.setText(String.valueOf(d.port));connect();
            }).setNegativeButton("Вручную",null).show();
        });
    }
    private void help(){
        new AlertDialog.Builder(this).setTitle("Подготовка Android TV / Google TV").setMessage(
            "1. На телевизоре откройте Настройки → Система → Об устройстве.\n\n"+
            "2. Нажмите номер сборки 7 раз. Откройте параметры разработчика.\n\n"+
            "3. Включите отладку по сети, если она доступна. Введите IP и порт ТВ.\n\n"+
            "4. Подтвердите RSA-разрешение на экране телевизора.\n\n"+
            "Если доступно только сопряжение по коду или USB, текущий установщик может не подключиться. Не открывайте порт на роутере и не прошивайте телевизор. Samsung Tizen и LG webOS не поддерживаются.")
            .setPositiveButton("Понятно",null).show();
    }
    private void recovery(){
        new AlertDialog.Builder(this).setTitle("Безопасный запуск и возврат").setMessage(
            "После установки откройте NOIR TV через список приложений телевизора. Проверьте пульт, кнопку Назад и выход.\n\n"+
            "Нажмите Home на пульте для возврата к штатному экрану. Мастер не меняет HOME.\n\n"+
            "При необходимости удалите только NOIR TV в Настройки → Приложения. Не удаляйте системные приложения.\n\n"+
            "Если связь прервалась во время установки, переподключитесь и проверьте список приложений перед повтором. После работы выключите отладку.")
            .setPositiveButton("Понятно",null).show();
    }
    private void shareReport(){
        Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_TEXT,diagnosticReport);
        startActivity(Intent.createChooser(send,"Отчёт NOIR TV"));
    }
    private void confirmInstall(){
        if(!connected||!diagnosed||approved==null)return;
        new AlertDialog.Builder(this).setTitle("Установка на "+model).setMessage(
            "Установить только "+approved.packageName+"? Штатный лаунчер, настройки и прошивка не меняются. Существующее приложение не будет перезаписано.")
            .setNegativeButton("Отмена",null).setPositiveButton("Установить",(d,w)->task("Проверка свободного места…",()->installApproved())).show();
    }
    private void installApproved()throws Exception{
        if(adb==null||approved==null||!diagnosed)throw new IOException("Нет проверенного APK или диагностики");
        String before=adb.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME");
        String disk=adb.shell("df -k /data");
        String[] rows=disk.split("\\r?\n"), cols=rows[rows.length-1].trim().split("\\s+");
        if(cols.length<6)throw new IOException("Не удалось определить свободное место");
        long freeKb=Long.parseLong(cols[3]);
        if(freeKb<262144+3*approved.file.length()/1024)throw new IOException("Недостаточно места для безопасной установки");
        step("Передача и установка отдельного приложения");
        try{
            adb.installFresh(approved,n->percent((int)Math.min(99,n*100/approved.file.length())));
            String after=adb.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME");
            if(!before.equals(after))throw new IOException("Главный экран изменился неожиданно. Не продолжайте настройку.");
            note("Пакет установлен, штатный HOME не изменился. Откройте NOIR TV на телевизоре и проверьте пульт.");
            clearApproved();runOnUiThread(()->recovery());
        }catch(Exception e){note("Установка не подтверждена. Проверьте список приложений на ТВ. Повторять автоматически не будем.");closeAdb();throw e;}
    }
    private void checkUpdate()throws Exception{
        JSONArray releases=new JSONArray(readJson("https://api.github.com/repos/"+REPO+"/releases?per_page=30"));
        String link=null,version=null;long best=1001000;
        for(int i=0;i<releases.length();i++){
            JSONObject r=releases.getJSONObject(i);if(r.optBoolean("draft"))continue;
            JSONArray assets=r.getJSONArray("assets");
            for(int j=0;j<assets.length();j++){
                JSONObject a=assets.getJSONObject(j);
                Matcher m=Pattern.compile("NOIR-Setup-([0-9]{1,3})\\.([0-9]{1,3})\\.([0-9]{1,3})-[A-Za-z0-9_-]+\\.apk").matcher(a.optString("name"));
                if(!m.matches())continue;
                long v=Long.parseLong(m.group(1))*1000000+Long.parseLong(m.group(2))*1000+Long.parseLong(m.group(3));
                String url=r.optString("html_url");
                if(v>best&&url.startsWith("https://github.com/"+REPO+"/releases/tag/")){
                    best=v;version=m.group(1)+"."+m.group(2)+"."+m.group(3);link=url;
                }
            }
        }
        if(link==null){note("Новых версий установщика не найдено.");return;}
        final String target=link, next=version;
        runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Доступна версия "+next).setMessage(
            "Открыть официальный релиз GitHub? Установку подтвердит Android. Тестовые подписи могут отличаться; автоматическая замена не выполняется.")
            .setNegativeButton("Позже",null).setPositiveButton("Открыть",(d,w)->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(target)))).show());
    }
    @Override protected void onDestroy(){discovery.cancel();worker.execute(()->closeAdb());worker.shutdown();super.onDestroy();}
}
