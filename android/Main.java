package dev.disgrace.airdisk;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

public class Main extends Activity {
 static final int mint=0xff75efd1, ink=0xff0a1120, gray=0xff9aafc9;
 static final String DIR=Environment.DIRECTORY_DOWNLOADS+"/AirDisk/";
 static final Uri STORE=MediaStore.Downloads.EXTERNAL_CONTENT_URI;
 static final String[] cols={"_id","_display_name","_size","date_modified"};
 static final String filter="relative_path=? AND is_pending=0 AND owner_package_name=?";
 TextView status,heading,detail;LinearLayout link,send;LinearLayout body;
 volatile SSLSocket socket;volatile int session;
 Camera camera;Dialog dialog;
 ConcurrentLinkedQueue<Long> queue=new ConcurrentLinkedQueue<>();
 ExecutorService worker=Executors.newSingleThreadExecutor();
 ProgressBar meter;
 LinearLayout recent,panel;
 TextView pct,freeLine;
 boolean light,online,connecting;
 String message="";
 int percent=-1,fg,muted,accent,base,surface,border,tint;
 int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
 GradientDrawable round(int fill,int radius,int stroke){
   GradientDrawable b=new GradientDrawable();b.setColor(fill);b.setCornerRadius(dp(radius));if(stroke!=0)b.setStroke(dp(1),stroke);return b;
 }
 void touch(View v,GradientDrawable b,View.OnClickListener action){
   v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x403db59e),b,null));
   v.setOnClickListener(action);
 }
 <T extends View>T append(LinearLayout parent,T v,int width,int height,int top,float weight){
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width<0?width:dp(width),height<0?height:dp(height),weight);
   lp.topMargin=dp(top);parent.addView(v,lp);return v;
 }
 LinearLayout group(LinearLayout p,boolean vertical,int top){
   LinearLayout v=append(p,new LinearLayout(this),-1,-2,top,0);v.setOrientation(vertical?1:0);
   if(!vertical)v.setGravity(Gravity.CENTER_VERTICAL);return v;
 }
 TextView label(LinearLayout p,String text,int size,int color,int top,boolean strong){
   TextView v=append(p,new TextView(this),p.getOrientation()==1?-1:-2,-2,top,0);
   v.setText(text);v.setTextColor(color);v.setTextSize(size);v.setIncludeFontPadding(false);
   v.setTypeface(Typeface.create(strong?"sans-serif-medium":"sans-serif",0));return v;
 }
 void expand(View v){LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)v.getLayoutParams();lp.width=0;lp.weight=1;}
 class Glyph extends View{
   String shape;int color;
   Glyph(String name,int c){super(Main.this);shape=name;color=c;}
   protected void onDraw(Canvas c){
    Paint p=new Paint(1);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    float k=Math.min(getWidth(),getHeight())/(shape.equals("theme")?48f:24f);c.translate(getWidth()/2f-12*k,getHeight()/2f-12*k);c.scale(k,k);
    if(shape.equals("theme")){
     if(light){Path m=new Path();m.moveTo(20,15);m.cubicTo(16,24,2,20,4,10);m.quadTo(5,5,10,4);m.cubicTo(7,11,14,18,20,15);c.drawPath(m,p);}
     else{c.drawCircle(12,12,4,p);for(int i=0;i<8;i++){c.drawLine(12,2,12,4,p);c.rotate(45,12,12);}}
    }else if(shape.equals("folder")){
     Path f=new Path();f.moveTo(2,5);f.lineTo(9,5);f.lineTo(12,8);f.lineTo(22,8);f.lineTo(22,20);f.lineTo(2,20);f.close();c.drawPath(f,p);c.drawLine(2,11,22,11,p);
    }else if(shape.equals("scan")){
     for(int i=0;i<4;i++){c.drawLine(3,8,3,3,p);c.drawLine(3,3,8,3,p);c.rotate(90,12,12);}c.drawLine(6,12,18,12,p);
    }else if(shape.equals("send")){
     c.drawLines(new float[]{12,15,12,3,6,9,12,3,12,3,18,9,3,15,3,20,3,20,21,20,21,20,21,15},p);
    }else if(shape.equals("file")){
     c.drawRoundRect(5,2,19,22,3,3,p);c.drawLines(new float[]{9,10,15,10,9,14,13,14},p);
    }else c.drawLines(new float[]{9,6,15,12,15,12,9,18},p);
   }
 }
 LinearLayout action(String icon,String name,View.OnClickListener fn){
   LinearLayout row=group(panel,false,14);row.setMinimumHeight(dp(54));row.setGravity(Gravity.CENTER);row.setPadding(dp(6),dp(10),dp(6),dp(10));
   touch(row,round(light?0xff09695d:mint,16,0),fn);
   int col=light?Color.WHITE:ink;
   append(row,new Glyph(icon,col),23,23,0,0);
   label(row,name,16,col,0,true).setPadding(dp(10),0,0,0);
   return row;
 }
 void report(String s){runOnUiThread(()->{
   message=s;percent=-1;detail.setText(s);detail.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);
   meter.setVisibility(View.GONE);pct.setVisibility(View.GONE);
 });}
 void progress(int p){runOnUiThread(()->{percent=p;pct.setText(p+"%");pct.setVisibility(View.VISIBLE);meter.setVisibility(View.VISIBLE);meter.setProgress(p);});}
 void state(boolean active,String s){
   online=active;connecting=false;message=s;percent=-1;drawPage();
   if(active)getWindow().addFlags(128);else getWindow().clearFlags(128);
 }
 protected void onCreate(Bundle b){
   super.onCreate(b);light=getPreferences(0).getBoolean("light",false);
   drawPage();
 }
 void drawPage(){
   base=light?0xfff3f7fa:0xff0a111b;surface=light?Color.WHITE:0xff142332;
   fg=light?0xff102337:0xfff4f9ff;muted=light?0xff486477:0xffa9bfd1;
   accent=light?0xff006b60:mint;tint=light?0xffd0f2e9:0xff153c40;border=light?0xffcfdee6:0xff294352;
   Window window=getWindow();window.setStatusBarColor(base);window.setNavigationBarColor(base);
   window.getDecorView().setSystemUiVisibility(light?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
   ScrollView sc=new ScrollView(this);
   sc.setBackground(new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{light?0xffdcf6ef:0xff113037,base,base}));
   body=new LinearLayout(this);body.setOrientation(1);sc.addView(body);setContentView(sc);
   final LinearLayout page=body;
   int edge=Math.max(dp(20),(getResources().getDisplayMetrics().widthPixels-dp(520))/2);
   page.setPadding(edge,dp(16),edge,dp(22));
   sc.setOnApplyWindowInsetsListener((v,i)->{page.setPadding(edge,i.getSystemWindowInsetTop()+dp(16),edge,i.getSystemWindowInsetBottom()+dp(22));return i;});
   LinearLayout row=group(body,false,0);
   ImageView logo=append(row,new ImageView(this),40,40,0,0);logo.setImageResource(getApplicationInfo().icon);
   TextView brand=label(row,"AirDisk",22,fg,0,true);brand.setPadding(dp(8),0,0,0);brand.setTypeface(Typeface.DEFAULT_BOLD);expand(brand);
   status=label(row,online?"●  На связи":connecting?"●  Поиск":"●  Ожидание",12,accent,0,true);
   status.setBackground(round(tint,22,0));status.setPadding(dp(10),dp(7),dp(10),dp(7));
   Glyph theme=append(row,new Glyph("theme",fg),46,46,0,0);
   ((LinearLayout.LayoutParams)theme.getLayoutParams()).leftMargin=dp(8);
   theme.setContentDescription(light?"Тёмная тема":"Светлая тема");
   touch(theme,round(surface,16,border),v->{light=!light;getPreferences(0).edit().putBoolean("light",light).apply();drawPage();});
   label(body,online?"02    /    ПЕРЕДАЧА":"01    /    ПОДКЛЮЧЕНИЕ",11,accent,25,true).setLetterSpacing(.1f);
   heading=label(body,online?"ПК подключён":"Подключи ПК",31,fg,7,true);heading.setTypeface(Typeface.DEFAULT_BOLD);heading.setLetterSpacing(-.035f);
   label(body,online?"Для отправки на ПК выбери файл ниже. Для приёма оставь AirDisk открытым.":"Открой AirDisk на компьютере. Оба устройства должны быть в одной сети Wi-Fi.",15,muted,9,false).setLineSpacing(dp(3),1);
   panel=group(body,true,18);panel.setBackground(round(surface,24,border));panel.setPadding(dp(14),dp(14),dp(14),dp(14));
   if(!online){
     ImageView art=append(panel,new ImageView(this),-1,Math.min(150,Math.max(92,getResources().getConfiguration().screenHeightDp/6)),0,0);
     art.setImageResource(getResources().getIdentifier("devices","drawable",getPackageName()));
   }else{
     label(panel,"Память телефона",14,muted,2,false);
     freeLine=label(panel,"Проверяю свободное место…",18,fg,5,true);
   }
   LinearLayout feedback=group(panel,false,0);feedback.setBaselineAligned(false);
   detail=label(feedback,message,14,accent,10,false);detail.setPadding(0,0,dp(8),dp(2));expand(detail);detail.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
   pct=label(feedback,percent+"%",14,fg,10,true);pct.setPadding(0,0,0,dp(2));pct.setVisibility(percent<0?View.GONE:View.VISIBLE);
   meter=append(panel,new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal),-1,7,9,0);
   meter.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));meter.setProgress(Math.max(0,percent));meter.setVisibility(percent<0?View.GONE:View.VISIBLE);
   if(online){
     send=action("send","Отправить на ПК",v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),9));
     send.setEnabled(!copying);send.setAlpha(copying?.5f:1f);
     TextView end=label(panel,"Отключиться",14,muted,6,true);end.setGravity(Gravity.CENTER);end.setMinHeight(dp(44));touch(end,round(surface,14,0),v->disconnect());
   }else{
     link=action("scan",connecting?"Подключение…":"Сканировать QR-код",v->{
       if(checkSelfPermission("android.permission.CAMERA")!=0)requestPermissions(new String[]{"android.permission.CAMERA"},1);else scan();});
     link.setEnabled(!connecting);
   }
   label(body,"Файлы AirDisk",19,fg,22,true);
   LinearLayout folder=group(body,false,11);folder.setPadding(dp(16),dp(15),dp(14),dp(15));
   append(folder,new Glyph("folder",accent),24,24,0,0);
   TextView dir=label(folder,"Загрузки  /  AirDisk",15,fg,0,true);dir.setPadding(dp(12),0,0,0);expand(dir);append(folder,new Glyph("arrow",muted),18,18,0,0);
   touch(folder,round(surface,17,border),v->{try{startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));}catch(Exception e){report("Открой папку Загрузки в приложении Файлы.");}});
   recent=group(body,true,6);refreshFiles();
 }
 boolean copying;
 void openFile(Uri uri,String name){
   String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
   String kind=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
   try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,kind==null?"*/*":kind).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
   catch(Exception e){Toast.makeText(this,"Нет приложения для этого файла",Toast.LENGTH_SHORT).show();}
 }
 void refreshFiles(){
   if(worker.isShutdown())return;
   final LinearLayout target=recent;
   worker.execute(()->{
     ArrayList<String[]> files=new ArrayList<>();boolean failed=false;
     try(Cursor c=getContentResolver().query(STORE,cols,filter,new String[]{DIR,getPackageName()},"date_modified DESC")){
       while(c!=null&&files.size()<3&&c.moveToNext())files.add(new String[]{c.getString(0),c.getString(1),android.text.format.Formatter.formatFileSize(this,c.getLong(2))});
     }catch(Exception e){failed=true;}
     String empty=failed?"Не удалось прочитать список файлов.":"Здесь появятся последние файлы, переданные через AirDisk.";
     File disk=Environment.getExternalStorageDirectory();
     String storage=android.text.format.Formatter.formatFileSize(this,disk.getUsableSpace())+" свободно из "+android.text.format.Formatter.formatFileSize(this,disk.getTotalSpace());
     runOnUiThread(()->{
       if(target!=recent||isDestroyed())return;
       if(online)freeLine.setText(storage);
       bindFiles(target,files,empty);
     });
   });
 }
 void bindFiles(LinearLayout target,ArrayList<String[]> files,String empty){
       target.removeAllViews();
       if(files.isEmpty())label(target,empty,14,muted,6,false).setLineSpacing(dp(2),1);
       for(String[] f:files){
         LinearLayout r=group(target,false,2);r.setPadding(dp(12),dp(13),dp(12),dp(13));
         append(r,new Glyph("file",accent),20,20,0,0);
         TextView name=label(r,f[1],14,fg,0,true);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);name.setPadding(dp(10),0,dp(8),0);expand(name);
         label(r,f[2],13,muted,0,false);
         touch(r,round(Color.TRANSPARENT,13,0),v->openFile(ContentUris.withAppendedId(STORE,Long.parseLong(f[0])),f[1]));
       }
 }
 protected void onRestart(){super.onRestart();refreshFiles();}
 public void onRequestPermissionsResult(int n,String[] p,int[] r){if(r.length>0&&r[0]==0)scan();else report("Для сканирования нужен доступ к камере.");}
 void stopCamera(){if(camera!=null){camera.setPreviewCallback(null);camera.stopPreview();camera.release();camera=null;}}
 protected void onPause(){super.onPause();if(dialog!=null)dialog.dismiss();stopCamera();}
 protected void onDestroy(){disconnect();worker.shutdown();super.onDestroy();}
 void disconnect(){session++;SSLSocket s=socket;socket=null;if(s!=null)new Thread(()->{try{s.close();}catch(Exception ignored){}}).start();queue.clear();state(false,"Соединение закрыто. Для нового подключения отсканируй код ещё раз.");}
 void scan(){
 dialog=new Dialog(this);dialog.requestWindowFeature(1);SurfaceView sv=new SurfaceView(this);FrameLayout layer=new FrameLayout(this);layer.addView(sv);dialog.setContentView(layer);
 View frame=new View(this){
   protected void onDraw(Canvas c){
     Paint p=new Paint(1);float w=getWidth(),h=getHeight(),x=w/2,y=h*.45f;
     float r=Math.min(w*.37f,h*.28f);
     Path mask=new Path();mask.setFillType(Path.FillType.EVEN_ODD);
     mask.addRect(0,0,w,h,Path.Direction.CW);
     mask.addRoundRect(x-r,y-r,x+r,y+r,dp(22),dp(22),Path.Direction.CW);
     p.setColor(0x9505101b);c.drawPath(mask,p);
     p.setStyle(Paint.Style.STROKE);p.setColor(mint);p.setStrokeWidth(dp(3));p.setStrokeCap(Paint.Cap.ROUND);
     for(int i=0;i<4;i++){Path a=new Path();a.moveTo(x-r,y-r+dp(44));a.lineTo(x-r,y-r+dp(22));a.quadTo(x-r,y-r,x-r+dp(22),y-r);a.lineTo(x-r+dp(44),y-r);c.drawPath(a,p);c.rotate(90,x,y);}
   }};
 layer.addView(frame);
 TextView guide=new TextView(this);guide.setText("Наведи камеру на QR-код AirDisk");guide.setTextSize(15);guide.setTextColor(Color.WHITE);guide.setGravity(Gravity.CENTER);
 layer.addView(guide,new FrameLayout.LayoutParams(-1,dp(60),Gravity.TOP));
 TextView cancel=new TextView(this);cancel.setText("Отмена");cancel.setTextSize(16);cancel.setTextColor(mint);cancel.setGravity(Gravity.CENTER);
 touch(cancel,round(ink,16,0),v->dialog.dismiss());
 FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(dp(160),dp(48),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);cp.bottomMargin=dp(12);layer.addView(cancel,cp);
dialog.setOnDismissListener(d->stopCamera());
 sv.getHolder().addCallback(new SurfaceHolder.Callback(){
 public void surfaceDestroyed(SurfaceHolder h){stopCamera();}
 public void surfaceChanged(SurfaceHolder h,int f,int w,int z){}
 public void surfaceCreated(SurfaceHolder h){try{
 camera=Camera.open();Camera.Parameters p=camera.getParameters();
 if(p.getSupportedFocusModes().contains("continuous-picture"))p.setFocusMode("continuous-picture");
 Camera.Size best=null;for(Camera.Size z:p.getSupportedPreviewSizes())if(z.width<=1280&&(best==null||z.width>best.width))best=z;
 if(best!=null)p.setPreviewSize(best.width,best.height);camera.setParameters(p);camera.setDisplayOrientation(90);camera.setPreviewDisplay(h);
 Camera.Size size=camera.getParameters().getPreviewSize();
 camera.setPreviewCallback(new Camera.PreviewCallback(){boolean busy;
 public void onPreviewFrame(byte[] data,Camera c){if(busy||data==null)return;busy=true;
 byte[] y=Arrays.copyOf(data,size.width*size.height);
 worker.execute(()->{String value=null;try{
 LuminanceSource l=new PlanarYUVLuminanceSource(y,size.width,size.height,0,0,size.width,size.height,false);
 value=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(l))).getText();
 }catch(Exception ignored){}final String v=value;
 runOnUiThread(()->{busy=false;if(camera==c&&v!=null&&v.matches("AD1\\|[0-9.]{7,15}\\|[0-9a-f]{64}\\|[0-9a-f]{48}")){stopCamera();dialog.dismiss();connect(v.split("\\|"));}});});}});
 camera.startPreview();}catch(Exception e){dialog.dismiss();report("Камера недоступна.");}}});
 dialog.show();int w=getResources().getDisplayMetrics().widthPixels-dp(40);dialog.getWindow().setLayout(w,(int)(w*1.4));}
 static byte[] unhex(String hex){byte[] b=new byte[hex.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);return b;}
 void connect(String[] a){
 final int id=++session;connecting=true;message="Подключаюсь к "+a[1]+"…";drawPage();
 new Thread(()->{try{
 SSLContext ctx=SSLContext.getInstance("TLS");
 ctx.init(null,new TrustManager[]{new X509TrustManager(){
 public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
 public void checkClientTrusted(X509Certificate[] c,String s)throws CertificateException{throw new CertificateException();}
 public void checkServerTrusted(X509Certificate[] c,String s)throws CertificateException{try{
 if(!MessageDigest.isEqual(unhex(a[2]),MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded())))throw new CertificateException();
 }catch(Exception e){throw new CertificateException(e);}}}},null);
 try(SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket()){
 s.connect(new InetSocketAddress(a[1],45841),8000);s.setSoTimeout(30000);s.setTcpNoDelay(true);s.startHandshake();
 DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));
 out.write(unhex(a[3]));out.flush();if(!"AD1".equals(new String(read(in),"UTF-8"))||id!=session)return;
 socket=s;runOnUiThread(()->{if(session==id)state(true,"");});
 new Exchange().serve(in,out,id);
 }}catch(Exception ignored){}finally{runOnUiThread(()->{if(session==id){socket=null;queue.clear();state(false,"Нет связи. Проверь Wi-Fi и разрешение AirDisk в брандмауэре частной сети на ПК. Отсканируй новый код.");}});}}).start();}
 static byte[] read(DataInputStream in)throws IOException{int n=Integer.reverseBytes(in.readInt());if(n<1||n>1048600)throw new IOException();byte[] b=new byte[n];in.readFully(b);return b;}
 String b64(String name){return Base64.encodeToString(name.getBytes(StandardCharsets.UTF_8),Base64.NO_WRAP);}
 Uri begin(String name)throws IOException{
 if(name.isEmpty()||name.contains("/")||name.contains("\\")||name.startsWith(".")||name.contains("\0"))throw new IOException();
 ContentValues v=new ContentValues();v.put("_display_name",name);v.put("relative_path",DIR);v.put("mime_type","application/octet-stream");v.put("is_pending",1);
 Uri u=getContentResolver().insert(STORE,v);if(u==null)throw new IOException();return u;}
 void finishFile(Uri u)throws IOException{ContentValues v=new ContentValues();v.put("is_pending",0);if(getContentResolver().update(u,v,null,null)!=1)throw new IOException();}
 protected void onActivityResult(int n,int result,Intent data){
 super.onActivityResult(n,result,data);if(result!=RESULT_OK||data==null||data.getData()==null||socket==null)return;
 Uri source=data.getData();int id=session;copying=true;send.setEnabled(false);send.setAlpha(.5f);report("Копирую файл в Загрузки / AirDisk…");
 worker.execute(()->{Uri u=null;try{
 String name="File";try(Cursor c=getContentResolver().query(source,new String[]{"_display_name"},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}
 u=begin(name);
 try(InputStream input=getContentResolver().openInputStream(source);OutputStream out=getContentResolver().openOutputStream(u)){
 byte[] buf=new byte[262144];for(int k;(k=input.read(buf))!=-1;){if(session!=id)throw new IOException();out.write(buf,0,k);}}
 finishFile(u);long key=ContentUris.parseId(u);u=null;if(id==session){queue.add(key);report("Отправляю "+name+"…");}
 }catch(Exception e){report("Не удалось скопировать файл. Проверь свободное место.");}finally{if(u!=null)getContentResolver().delete(u,null,null);runOnUiThread(()->{copying=false;send.setEnabled(true);send.setAlpha(1f);refreshFiles();});}});}
 class Exchange {
 Uri pending;OutputStream file;long remaining,total;int last;
 String list(){
 File d=Environment.getExternalStorageDirectory();
 StringBuilder b=new StringBuilder(d.getTotalSpace()+" "+d.getUsableSpace()+" "+(queue.isEmpty()?"-":queue.peek()));
 try(Cursor c=getContentResolver().query(STORE,cols,filter,new String[]{DIR,getPackageName()},"date_modified DESC")){
 while(c!=null&&c.moveToNext()){b.append("\n").append(c.getLong(0)).append(" ").append(b64(c.getString(1))).append(" ").append(c.getLong(2)).append(" ").append(c.getLong(3));}}
 return b.toString();}
 void abort(){try{if(file!=null)file.close();}catch(Exception ignored){}file=null;if(pending!=null)getContentResolver().delete(pending,null,null);pending=null;}
 byte[] handle(byte[] data)throws Exception{
 if(data[0]=='D'){if(file==null||data.length-1>remaining)throw new IOException();file.write(data,1,data.length-1);remaining-=data.length-1;int p=(int)(100.0*(total-remaining)/Math.max(1,total));if(p!=last){progress(p);last=p;}return new byte[1];}
 String[] args=new String(data,"UTF-8").split(" ");
 switch(args[0]){
 case "L":return ("\0"+list()).getBytes("UTF-8");
 case "A":queue.remove(Long.valueOf(args[1]));report("Файл сохранён на ПК в Загрузки / AirDisk.");break;
 case "B":
 abort();last=-1;total=remaining=Long.parseLong(args[2]);if(remaining<0||remaining>Environment.getExternalStorageDirectory().getUsableSpace())throw new IOException();
 String name=new String(Base64.decode(args[1],0),"UTF-8");pending=begin(name);file=new BufferedOutputStream(getContentResolver().openOutputStream(pending));report("Получаю "+name+"…");break;
 case "E":if(remaining!=0||pending==null)throw new IOException();file.close();file=null;finishFile(pending);pending=null;runOnUiThread(()->refreshFiles());report("Файл сохранён в Загрузки / AirDisk.");break;
 case "X":abort();report("Передача отменена.");break;
 case "R":
 Uri u=ContentUris.withAppendedId(STORE,Long.parseLong(args[1]));
 try(Cursor c=getContentResolver().query(u,cols,filter,new String[]{DIR,getPackageName()},null)){if(c==null||!c.moveToFirst())throw new IOException();}
 int size=Integer.parseInt(args[3]);if(size<1||size>1048576)throw new IOException();
 try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(u,"r");FileInputStream f=new FileInputStream(fd.getFileDescriptor())){
 f.getChannel().position(Long.parseLong(args[2]));byte[] buf=new byte[size+1];int k=f.read(buf,1,size);if(k<0)throw new IOException();return Arrays.copyOf(buf,k+1);}
 default:throw new IOException();}
 return new byte[1];}
 void serve(DataInputStream in,DataOutputStream out,int id)throws Exception{
 try{while(session==id){byte[] data=read(in),resp;
 try{resp=handle(data);}catch(Exception e){abort();resp=new byte[]{1};report("Ошибка передачи. Проверь файл и свободное место.");}
 out.writeInt(Integer.reverseBytes(resp.length));out.write(resp);out.flush();}}finally{abort();}}
 }
}
