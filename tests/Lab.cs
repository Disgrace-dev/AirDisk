using System;
using System.IO;
using System.Text;
using System.Linq;
using System.Diagnostics;
using System.Windows.Markup;
class Lab{
 public static int Run(){
 var win=(System.Windows.Window)XamlReader.Load(typeof(App).Assembly.GetManifestResourceStream("Panel.xaml"));Console.WriteLine("XAML OK");
 var dir=Path.Combine(Directory.GetCurrentDirectory(),".tools",Guid.NewGuid().ToString());Directory.CreateDirectory(dir);
 var test=new byte[2367084];new Random(453).NextBytes(test);
 string path=Path.Combine(dir,"Мой файл.bin");File.WriteAllBytes(path,test);
 using(var c=new Channel("127.0.0.1")){
 byte[] qr=c.Frame();
 var pi=new ProcessStartInfo("java","-cp .tools;"+Environment.GetEnvironmentVariable("QRJAR")+" Mock");
 pi.RedirectStandardInput=true;pi.UseShellExecute=false;pi.CreateNoWindow=true;
 var mock=Process.Start(pi);mock.StandardInput.BaseStream.Write(qr,0,qr.Length);mock.StandardInput.Close();
 if(Encoding.ASCII.GetString(c.Frame())!="READY")throw new Exception();Console.WriteLine("QR + TLS OK");
 c.Upload(path,s=>{});var item=c.Refresh();if(item==null||item.Name!="Мой файл.bin")throw new Exception();
 var receive=c.Receive(item,dir,s=>{});if(receive==path||!test.SequenceEqual(File.ReadAllBytes(receive)))throw new Exception();
 Console.WriteLine("Send + receive + collision OK");
 string mount="ZYXWVUTSRQPONMLKJIHG".First(x=>!DriveInfo.GetDrives().Any(d=>d.Name[0]==x))+":";
 using(var disk=new Mount(c,mount)){
 System.Threading.Thread.Sleep(700);
 var file=Directory.GetFiles(mount+"\\").Single();
 if(!File.ReadAllBytes(file).SequenceEqual(test))throw new Exception();
 Console.WriteLine("WinFsp OK "+test.Length);
 }
 }
 return 0;
 }
}
