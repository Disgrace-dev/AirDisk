import java.net.*;
import java.util.*;
import java.io.*;
import java.security.*;
import java.security.cert.*;
import javax.net.ssl.*;
import com.google.zxing.qrcode.decoder.Decoder;
class Mock {
 static byte[] read(DataInputStream d)throws Exception{int n=Integer.reverseBytes(d.readInt());return d.readNBytes(n);}
 public static void main(String[] args)throws Exception{
 byte[] code=System.in.readAllBytes();int n=(int)Math.sqrt(code.length);boolean[][] q=new boolean[n][n];for(int i=0;i<code.length;i++)q[i/n][i%n]=code[i]!=0;
 String[] a=new Decoder().decode(q).getText().split("\\|");
 SSLContext ctx=SSLContext.getInstance("TLS");
 ctx.init(null,new TrustManager[]{new X509TrustManager(){
 public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
 public void checkClientTrusted(X509Certificate[] c,String s)throws CertificateException{throw new CertificateException();}
 public void checkServerTrusted(X509Certificate[] c,String s)throws CertificateException{try{
 if(!MessageDigest.isEqual(HexFormat.of().parseHex(a[2]),MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded())))throw new CertificateException();
 }catch(Exception e){throw new CertificateException(e);}}}},null);
 try(SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket(a[1],45841)){
 s.setSoTimeout(15000);DataOutputStream out=new DataOutputStream(s.getOutputStream());DataInputStream in=new DataInputStream(s.getInputStream());
 out.write(HexFormat.of().parseHex(a[3]));out.flush();read(in);
 ByteArrayOutputStream b=new ByteArrayOutputStream();String name="";byte[] data=null;
 for(;;){byte[] r=read(in);byte[] resp={0};if(r[0]=='D')b.write(r,1,r.length-1);
 else{String[] f=new String(r,"UTF-8").split(" ");
 switch(f[0]){case "B":name=f[1];break;case "E":data=b.toByteArray();break;
 case "L":resp=("\0"+"64000000000 32000000000 42\n42 "+name+" "+data.length+" 1730000000").getBytes();break;
 case "R":int off=Integer.parseInt(f[2]);int count=Integer.parseInt(f[3]);resp=new byte[count+1];System.arraycopy(data,off,resp,1,count);break;}}
 out.writeInt(Integer.reverseBytes(resp.length));out.write(resp);out.flush();}
 }catch(EOFException end){}catch(SocketException end){}
 }
}
