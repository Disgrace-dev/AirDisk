using System;
using System.IO;
using System.Text;
using System.Net;
using System.Net.NetworkInformation;
using System.Linq;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Controls;
using System.Windows.Markup;
using System.Windows.Threading;
using System.Security.AccessControl;
using FI=Fsp.Interop.FileInfo;
using VI=Fsp.Interop.VolumeInfo;
using Fsp;
[assembly: System.Reflection.AssemblyVersion("1.0.0.0")]
[assembly: System.Reflection.AssemblyFileVersion("1.0.0.0")]
[assembly: System.Reflection.AssemblyProduct("AirDisk")]
class Entry {
 public string Id,Name;public long Length,Time;
 public FI Info(){ulong tm=(ulong)DateTimeOffset.FromUnixTimeSeconds(Time).UtcDateTime.ToFileTimeUtc();
 return new FI{FileAttributes=(uint)(Id=="0"?16:33),FileSize=(ulong)Length,AllocationSize=((ulong)Length+4095)/4096*4096,CreationTime=tm,ChangeTime=tm,LastAccessTime=tm,LastWriteTime=tm,IndexNumber=UInt64.Parse(Id)+1};}
}
class Channel:IDisposable {
 public Process proc;Stream tx;BinaryReader rx;object gate=new object();
 public volatile Entry[] files=new Entry[0];public ulong total,free;
 public static bool Safe(string name){
 if(String.IsNullOrWhiteSpace(name)||name.Length>210||name.TrimEnd(' ','.')!=name||name.IndexOfAny(Path.GetInvalidFileNameChars())>=0)return false;
 return !System.Text.RegularExpressions.Regex.IsMatch(name.Split('.')[0].Trim(),@"^(CON|PRN|AUX|NUL|COM[0-9¹²³]|LPT[0-9¹²³])$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
 }
 static string CorePath(){
   // The executable is a versioned resource. Verify the cached copy before reuse.
   using(var stream=typeof(Channel).Assembly.GetManifestResourceStream("airdisk-core.exe"))
   using(var sha=System.Security.Cryptography.SHA256.Create()){
     byte[] digest=sha.ComputeHash(stream);
     string dir=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"AirDisk","bin",BitConverter.ToString(digest).Replace("-",""));
     Directory.CreateDirectory(dir);
     string file=Path.Combine(dir,"airdisk-core.exe");
     if(!File.Exists(file)){
       string tmp=Path.Combine(dir,Guid.NewGuid()+".tmp");
       try{
         stream.Position=0;
         using(var output=new FileStream(tmp,FileMode.CreateNew,FileAccess.Write,FileShare.None))stream.CopyTo(output);
         try{File.Move(tmp,file);}catch(IOException){if(!File.Exists(file))throw;}
       }finally{if(File.Exists(tmp))File.Delete(tmp);}
     }
     using(var cached=File.OpenRead(file)){
       if(!digest.SequenceEqual(sha.ComputeHash(cached)))throw new InvalidDataException("Повреждён модуль AirDisk.");
     }
     return file;
   }
 }
 public Channel(string ip){
 var p=new ProcessStartInfo(CorePath(),ip);
 p.UseShellExecute=false;p.CreateNoWindow=true;p.RedirectStandardInput=p.RedirectStandardOutput=true;
 proc=Process.Start(p);tx=proc.StandardInput.BaseStream;rx=new BinaryReader(proc.StandardOutput.BaseStream);
 }
 public byte[] Frame(){int n=rx.ReadInt32();if(n<1||n>1048600)throw new IOException();byte[] b=rx.ReadBytes(n);if(b.Length!=n)throw new EndOfStreamException();return b;}
 public byte[] Request(string s){var b=Encoding.UTF8.GetBytes(s);return Request(b,b.Length);}
 public byte[] Request(byte[] b,int n){
 lock(gate){var h=BitConverter.GetBytes(n);tx.Write(h,0,4);tx.Write(b,0,n);tx.Flush();byte[] r=Frame();if(r[0]!=0)throw new InvalidDataException("Телефон отклонил запрос. Проверь место и доступность файла.");return r;}}
 public Entry Refresh(){
 var r=Request("L");var rows=Encoding.UTF8.GetString(r,1,r.Length-1).Split('\n');var head=rows[0].Split(' ');
 total=UInt64.Parse(head[0]);free=UInt64.Parse(head[1]);var list=new List<Entry>();var names=new HashSet<string>(StringComparer.OrdinalIgnoreCase);
 foreach(string row in rows.Skip(1)){var f=row.Split(' ');string name=Encoding.UTF8.GetString(Convert.FromBase64String(f[1]));
 if(!Safe(name)||!names.Add(name))continue;
 var item=new Entry{Id=UInt64.Parse(f[0]).ToString(),Name=name,Length=Int64.Parse(f[2]),Time=Int64.Parse(f[3])};
 if(item.Length>=0)list.Add(item);}
 files=list.OrderBy(e=>e.Name,StringComparer.OrdinalIgnoreCase).ToArray();
 return files.FirstOrDefault(e=>e.Id==head[2]);}
 public byte[] Read(Entry e,long offset,int count){
 var r=Request("R "+e.Id+" "+offset+" "+count);if(r.Length<=1||r.Length>count+1)throw new IOException();return r;}
 public void Upload(string path,Action<string> progress){
 using(var f=File.OpenRead(path)){
 Request("B "+Convert.ToBase64String(Encoding.UTF8.GetBytes(Path.GetFileName(path)))+" "+f.Length);
 try{byte[] buf=new byte[1048577];buf[0]=68;int n;while((n=f.Read(buf,1,buf.Length-1))>0){Request(buf,n+1);progress("На телефон   "+(int)(100.0*f.Position/f.Length)+"%");}Request("E");}
 catch{try{Request("X");}catch{}throw;}}}
 public string Receive(Entry e,string folder,Action<string> progress){
 if(!Safe(e.Name))throw new IOException();
 string tmp=Path.Combine(folder,Guid.NewGuid()+".part");
 try{
 using(var f=new FileStream(tmp,FileMode.CreateNew,FileAccess.Write,FileShare.None)){
 while(f.Position<e.Length){var b=Read(e,f.Position,(int)Math.Min(1048576,e.Length-f.Position));f.Write(b,1,b.Length-1);progress("На компьютер   "+(int)(100.0*f.Position/e.Length)+"%");}}
 string dst=Path.Combine(folder,e.Name);
 for(int n=1;File.Exists(dst)||Directory.Exists(dst);n++)dst=Path.Combine(folder,Path.GetFileNameWithoutExtension(e.Name)+" ("+n+")"+Path.GetExtension(e.Name));
 File.Move(tmp,dst);return dst;
 }finally{if(File.Exists(tmp))File.Delete(tmp);}
 }
 public void Dispose(){try{if(!proc.HasExited)proc.Kill();}catch{}}
}
class PhoneDrive:FileSystemBase {
 Channel c;Entry root=new Entry{Id="0",Name="",Time=DateTimeOffset.UtcNow.ToUnixTimeSeconds()};
 static byte[] sd=Security();
 static byte[] Security(){var s=new RawSecurityDescriptor("O:SYG:SYD:(A;;FRFX;;;WD)");byte[] b=new byte[s.BinaryLength];s.GetBinaryForm(b,0);return b;}
 public PhoneDrive(Channel ch){c=ch;}
 public override int Init(object host){var h=(FileSystemHost)host;h.SectorSize=512;h.SectorsPerAllocationUnit=8;h.FileInfoTimeout=800;h.CasePreservedNames=true;h.UnicodeOnDisk=true;h.FileSystemName="AirDisk";return 0;}
 public override int GetVolumeInfo(out VI info){info=new VI{TotalSize=c.total,FreeSize=c.free};info.SetVolumeLabel("AirDisk");return 0;}
 Entry Find(string path){return path=="\\"?root:c.files.FirstOrDefault(e=>String.Equals("\\"+e.Name,path,StringComparison.OrdinalIgnoreCase));}
 public override int GetSecurityByName(string path,out uint attrs,ref byte[] data){
 var e=Find(path);attrs=0;if(e==null)return STATUS_OBJECT_NAME_NOT_FOUND;attrs=e.Info().FileAttributes;if(data!=null)data=sd;return 0;}
 public override int GetSecurity(object n,object d,ref byte[] data){data=sd;return 0;}
 public override int Open(string path,uint opts,uint access,out object n,out object d,out FI info,out string normal){
 Entry e=Find(path);n=e;d=null;normal=null;info=new FI();if(e==null)return STATUS_OBJECT_NAME_NOT_FOUND;info=e.Info();normal="\\"+e.Name;return 0;}
 public override int GetFileInfo(object n,object d,out FI info){info=((Entry)n).Info();return 0;}
 public override bool ReadDirectoryEntry(object n,object d,string pattern,string marker,ref object context,out string name,out FI info){
 var it=context as IEnumerator<Entry>;if(it==null){it=c.files.Where(e=>marker==null||StringComparer.OrdinalIgnoreCase.Compare(marker,e.Name)<0).GetEnumerator();context=it;}
 name=null;info=new FI();if(!it.MoveNext())return false;name=it.Current.Name;info=it.Current.Info();return true;}
 public override int Read(object n,object d,IntPtr buf,ulong offset,uint len,out uint done){
 done=0;var e=(Entry)n;if(offset>=(ulong)e.Length)return STATUS_END_OF_FILE;
 try{while(done<len&&offset+done<(ulong)e.Length){int k=(int)Math.Min(1048576UL,Math.Min(len-done,(ulong)e.Length-offset-done));
 byte[] b=c.Read(e,(long)offset+done,k);Marshal.Copy(b,1,IntPtr.Add(buf,(int)done),b.Length-1);done+=(uint)b.Length-1;}return 0;}
 catch{return STATUS_IO_DEVICE_ERROR;}}
}
class Mount:IDisposable {
 FileSystemHost host;
 public Mount(Channel ch,string path){host=new FileSystemHost(new PhoneDrive(ch));if(host.Mount(path,null,false,0)<0)throw new IOException();}
 public void Dispose(){host.Unmount();host.Dispose();}
}
class App {
 Window w;Channel ch;IDisposable mounted;string drive,folder;bool sending,connected,closed;int version;
 T El<T>(string name)where T:FrameworkElement{return (T)w.FindName(name);}
 Button Btn(string name){return El<Button>(name);}
 void Say(string s){El<TextBlock>("State").Text=s;
 var bar=El<ProgressBar>("Bar");int value;
 if(s.EndsWith("%")&&Int32.TryParse(s.TrimEnd('%').Split(' ').Last(),out value)){
 bar.Visibility=Visibility.Visible;bar.Value=value;}else bar.Visibility=Visibility.Collapsed;}
 [DllImport("shell32.dll")]static extern int SHGetKnownFolderPath(ref Guid id,uint flags,IntPtr token,out IntPtr path);
 static string Downloads(){Guid id=new Guid("374DE290-123F-4565-9164-39C4925E467B");IntPtr p;Marshal.ThrowExceptionForHR(SHGetKnownFolderPath(ref id,0,IntPtr.Zero,out p));try{return Path.Combine(Marshal.PtrToStringUni(p),"AirDisk");}finally{Marshal.FreeCoTaskMem(p);}}
 static void Explore(string path){Process.Start("explorer.exe","\""+path+"\"");}
 static BitmapSource Pixels(byte[] qr){
 int n=(int)Math.Sqrt(qr.Length);int k=4;int size=(n+8)*k;byte[] image=new byte[size*size];
 for(int y=0;y<size;y++)for(int x=0;x<size;x++){
 int a=x/k-4,b=y/k-4;image[y*size+x]=(byte)(a>=0&&b>=0&&a<n&&b<n&&qr[b*n+a]==1?0:255);}
 return BitmapSource.Create(size,size,96,96,PixelFormats.Gray8,null,image,size);}
 void Mode(bool on){
 connected=on;
 El<TextBlock>("Section").Text=on?"02    /    ПЕРЕДАЧА":"01    /    ПОДКЛЮЧЕНИЕ";
 El<TextBlock>("Label").Text=on?"Файлы на телефоне · только чтение":"Сеть компьютера";
 El<Border>("Drop").Margin=new Thickness(0,0,0,52);El<Border>("QRCard").Visibility=El<ComboBox>("Net").Visibility=on?Visibility.Collapsed:Visibility.Visible;
 El<Border>("Drop").Visibility=Btn("Open").Visibility=on?Visibility.Visible:Visibility.Collapsed;
 El<TextBlock>("Badge").Text=on?"●   НА СВЯЗИ":"●   ОЖИДАНИЕ";
 El<TextBlock>("Title").Text=on?"Телефон подключён":"Подключи телефон";
 El<TextBlock>("Hint").Text=on?"Открой диск в Проводнике для просмотра. Чтобы отправить файлы на телефон, перетащи их в область справа.":"Подключи оба устройства к одной сети Wi-Fi.\n\nОткрой AirDisk на Android и отсканируй код справа.";
 Btn("Reset").Content=on?"Отключиться":"Новый код";Btn("Send").IsEnabled=true;
 }
 void End(){
 version++;if(ch!=null)ch.Dispose();ch=null;if(mounted!=null){mounted.Dispose();mounted=null;}drive=null;sending=false;Mode(false);El<Image>("QR").Source=null;}
 static string Letter(){var used=DriveInfo.GetDrives().Select(d=>d.Name[0]);return "PQRSTUVWXYZGHIJKLMN".First(c=>!used.Contains(c))+":";}
 Action<string> Progress(int v){return s=>w.Dispatcher.BeginInvoke(new Action(()=>{if(v==version)Say(s);}));}
 async void Start(){
 End();int v=version;var net=El<ComboBox>("Net");if(net.SelectedIndex<0){Say("Нет подключения к локальной сети. Подключись к Wi-Fi и перезапусти AirDisk.");return;}
 string ip=((string)net.SelectedItem).Split(' ')[0];Say("Создаю одноразовый код…");
 try{
 Channel c=ch=new Channel(ip);byte[] qr=await Task.Run(()=>c.Frame());if(v!=version)return;
 El<Image>("QR").Source=Pixels(qr);Say("Код действует для одного подключения. Не показывай его посторонним.");
 await Task.Run(()=>c.Frame());if(v!=version)return;
 El<Image>("QR").Source=null;
 await Task.Run(()=>c.Refresh());if(v!=version)return;
 try{drive=Letter();mounted=new Mount(c,drive);}catch{drive=null;}
 Mode(true);Btn("Open").IsEnabled=drive!=null;Btn("Open").Content=drive==null?"Для диска нужен WinFsp":"Открыть AirDisk ("+drive+")";
 Say("Отправленные с телефона файлы появятся в Загрузки / AirDisk.");
 while(v==version){
 if(!sending){
 Entry e=await Task.Run(()=>c.Refresh());if(v!=version)return;
 El<TextBlock>("Space").Text=String.Format("Файлов  {0}    •    Свободно  {1:F1} ГБ",c.files.Length,c.free/1073741824.0);
 if(e!=null){
 sending=true;Btn("Send").IsEnabled=false;
 string dst=await Task.Run(()=>c.Receive(e,folder,Progress(v)));if(v!=version)return;
 await Task.Run(()=>c.Request("A "+e.Id));if(v!=version)return;Say("В Загрузках   •   "+Path.GetFileName(dst));sending=false;Btn("Send").IsEnabled=true;
 }}
 await Task.Delay(1500);}
 }catch(Exception){if(v!=version||closed)return;bool was=connected;End();Say(was?"Связь прервана. Нажми «Новый код» для подключения.":"Не удалось начать сеанс. Проверь выбранную сеть и закрой вторую копию программы.");}}
 async void Send(string[] paths){
 if(sending||!connected||paths.Length==0)return;
 int v=version;Channel c=ch;sending=true;Btn("Send").IsEnabled=false;int count=0;
 try{foreach(var p in paths){if(!File.Exists(p)||Path.GetPathRoot(p).TrimEnd('\\')==drive)throw new IOException();
 await Task.Run(()=>c.Upload(p,Progress(v)));if(v!=version)return;count++;}
 Say("Сохранено на телефоне в Загрузки / AirDisk   •   "+count);}
 catch{if(v==version)Say("Не удалось отправить файл. Проверь место на телефоне. Передано "+count);}
 finally{if(v==version){sending=false;Btn("Send").IsEnabled=true;}}}
 [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr hwnd,int attr,ref int value,int size);
 bool light;
 static string ThemeFile {get{
 #if TEST
 return Path.GetFullPath(".tools/test-theme.txt");
 #else
 return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"AirDisk","theme.txt");
 #endif
 }}
 static bool LoadLight(){try{return File.ReadAllText(ThemeFile).Trim()=="light";}catch(IOException){}catch(UnauthorizedAccessException){}return false;}
 void ApplyTheme(bool useLight){
 light=useLight;
 Action<string,string,string> set=(name,night,day)=>{
 var color=(Color)ColorConverter.ConvertFromString("#"+(light?day:night));
 w.Resources[name]=new SolidColorBrush(color);
 if(name=="Canvas"||name=="Glow")w.Resources[name+"Color"]=color;
 };
 set("Canvas","0A111B","F3F7FA");
 set("Glow","134047","D3F4EC");
 set("Ink","F6FAFF","102337");
 set("Muted","B4C7DC","405B70");
 set("Label","97AEC2","52697F");
 set("Accent","80EED5","006B60");
 set("Card","B9132330","EAFFFFFF");
 set("Line","395462","B9CFD9");
 set("Surface","192938","FFFFFF");
 set("Button","223446","DFEBF1");
 set("BadgeBg","153739","CEEEE5");
 set("DropBg","102A32","F0FCF9");
 set("Track","314D60","CDE1E6");
 set("Selected","21554F","C5F1E6");
 set("Hover","31495E","E2EFF7");
 set("PopupBg","11212F","FFFFFF");
 set("StatusBg","131F2C","E4EDF4");
 Btn("Theme").Content=light?"☾   Тёмная тема":"☀   Светлая тема";
 Caption();
 }
 void Caption(){
 var h=new System.Windows.Interop.WindowInteropHelper(w).Handle;
 if(h==IntPtr.Zero)return;
 int dark=light?0:1,color=light?0xFAF7F3:0x1B110A;
 DwmSetWindowAttribute(h,20,ref dark,4);DwmSetWindowAttribute(h,35,ref color,4);
 }
 void SwitchTheme(){
 ApplyTheme(!light);
 try{Directory.CreateDirectory(Path.GetDirectoryName(ThemeFile));File.WriteAllText(ThemeFile,light?"light":"dark");}
 catch(IOException){Say("Тема изменена, но сохранить её не удалось.");}
 catch(UnauthorizedAccessException){Say("Нет доступа к папке настроек AirDisk.");}
 }
 void Run(){
 folder=Downloads();Directory.CreateDirectory(folder);
 w=(Window)XamlReader.Load(typeof(App).Assembly.GetManifestResourceStream("Panel.xaml"));
 var net=El<ComboBox>("Net");
 foreach(var nic in NetworkInterface.GetAllNetworkInterfaces().Where(n=>n.OperationalStatus==OperationalStatus.Up&&n.NetworkInterfaceType!=NetworkInterfaceType.Loopback).OrderBy(n=>n.NetworkInterfaceType==NetworkInterfaceType.Wireless80211?0:n.GetIPProperties().GatewayAddresses.Count>0?1:2)){
 foreach(var u in nic.GetIPProperties().UnicastAddresses.Where(u=>u.Address.AddressFamily==System.Net.Sockets.AddressFamily.InterNetwork&&!u.Address.ToString().StartsWith("169.254.")))net.Items.Add(u.Address+"   ·   "+nic.Name);}
 ApplyTheme(LoadLight());
 Btn("Theme").Click+=(s,e)=>SwitchTheme();
 w.SourceInitialized+=(s,e)=>Caption();
 net.SelectedIndex=net.Items.Count==0?-1:0;net.SelectionChanged+=(s,e)=>Start();w.Loaded+=(s,e)=>Start();
 w.Closed+=(s,e)=>{closed=true;End();};
 Btn("About").Click+=(s,e)=>Process.Start(new ProcessStartInfo("https://github.com/winfsp/winfsp"){UseShellExecute=true});
 Btn("Reset").Click+=(s,e)=>Start();Btn("Folder").Click+=(s,e)=>Explore(folder);Btn("Open").Click+=(s,e)=>{if(drive!=null)Explore(drive+"\\");};
 Btn("Send").Click+=(s,e)=>{var d=new Microsoft.Win32.OpenFileDialog{Multiselect=true};if(d.ShowDialog()==true)Send(d.FileNames);};
 w.DragOver+=(s,e)=>{bool ok=connected&&!sending&&e.Data.GetDataPresent(DataFormats.FileDrop);e.Effects=ok?DragDropEffects.Copy:DragDropEffects.None;e.Handled=true;El<Border>("Drop").Opacity=ok ? .72:1;};
 w.DragLeave+=(s,e)=>El<Border>("Drop").Opacity=1;
 w.Drop+=(s,e)=>El<Border>("Drop").Opacity=1;
 w.Drop+=(s,e)=>{if(e.Data.GetDataPresent(DataFormats.FileDrop))Send((string[])e.Data.GetData(DataFormats.FileDrop));};
 new Application().Run(w);}
 #if TEST
 public static void Preview(){
 var app=new App();app.w=(Window)XamlReader.Load(typeof(App).Assembly.GetManifestResourceStream("Panel.xaml"));
 var win=app.w;var net=app.El<ComboBox>("Net");net.Items.Add("192.168.1.24   ·   Wi-Fi");net.SelectedIndex=0;
 net.Items.Add("192.168.10.2   ·   Ethernet");net.Items.Add("10.0.0.5   ·   Домашняя сеть");
 var content=(FrameworkElement)win.Content;
 foreach(bool day in new[]{false,true}){
 app.ApplyTheme(!day);
 app.SwitchTheme();
 if(LoadLight()!=day || net.SelectedIndex!=0)throw new Exception("Theme persistence");
 Console.WriteLine("Saved theme OK: "+(day?"light":"dark"));
 foreach(bool on in new[]{false,true}){
 app.Mode(on);
 var sample=new byte[45*45];var rand=new Random(28);
 for(int i=0;i<sample.Length;i++){int x=i%45,y=i/45;bool corner=(x<8&&y<8)||(x>36&&y<8)||(x<8&&y>36);
 int d=Math.Max(Math.Abs((x>36?x-38:x)-3),Math.Abs((y>36?y-38:y)-3));
 sample[i]=(byte)(corner?(d==3||d<2?1:0):rand.Next(2));}
 app.El<Image>("QR").Source=Pixels(sample);app.El<TextBlock>("Space").Text="Файлов  12    •    Свободно  38,5 ГБ";app.Btn("Open").Content="Открыть AirDisk (P:)";
 app.Say(on?"На телефон   68%":"Код действует для одного подключения. Не показывай его посторонним.");
 content.Measure(new Size(830,584));content.Arrange(new Rect(0,0,830,584));content.UpdateLayout();
 var bmp=new RenderTargetBitmap(1660,1168,192,192,PixelFormats.Pbgra32);
 bmp.Render(content);var enc=new PngBitmapEncoder();enc.Frames.Add(BitmapFrame.Create(bmp));
 string suffix=day?"-light.png":".png";
 using(var f=File.Create((on?"dist/connected":"dist/pair")+suffix))enc.Save(f);
 if(!on){
 var pop=(System.Windows.Controls.Primitives.Popup)net.Template.FindName("PART_Popup",net);
 var menu=(FrameworkElement)pop.Child;
 menu.Measure(new Size(372,210));menu.Arrange(new Rect(menu.DesiredSize));menu.UpdateLayout();
 var shot=new RenderTargetBitmap(372,210,96,96,PixelFormats.Pbgra32);
 shot.Render(menu);var png=new PngBitmapEncoder();png.Frames.Add(BitmapFrame.Create(shot));
 using(var f=File.Create(".tools/net"+suffix))png.Save(f);
 }
 }
 }
 }
 #endif
 [STAThread]static int Main(){
 AppDomain.CurrentDomain.AssemblyResolve+=(s,e)=>e.Name.StartsWith("winfsp-msil,")?System.Reflection.Assembly.LoadFrom(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86),@"WinFsp\bin\winfsp-msil.dll")):null;
 #if TEST
 Preview();return Lab.Run();
 #else
 try{new App().Run();return 0;}catch(Exception ex){MessageBox.Show(ex.Message,"AirDisk");return 1;}
 #endif
 }
}
