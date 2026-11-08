package local.aito.localadb;
import android.content.Context;
import java.io.*;import java.net.*;import java.nio.*;import java.nio.charset.StandardCharsets;import java.security.*;import java.security.spec.*;import java.security.cert.*;import javax.net.ssl.*;
final class LocalClient implements Closeable {
 private Socket socket;private InputStream in;private OutputStream out;
 private static final int CNXN=0x4e584e43,STLS=0x534c5453,OPEN=0x4e45504f,OKAY=0x59414b4f,WRTE=0x45545257,CLSE=0x45534c43;
 static byte[] bytes(File f)throws Exception{try(FileInputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}}
 private byte[] read(int n)throws Exception{byte[] b=new byte[n];int off=0;while(off<n){int k=in.read(b,off,n-off);if(k<0)throw new EOFException();off+=k;}return b;}
 private static final class Packet{int cmd,a,b;byte[] data;}
 private Packet recv()throws Exception{ByteBuffer h=ByteBuffer.wrap(read(24)).order(ByteOrder.LITTLE_ENDIAN);Packet p=new Packet();p.cmd=h.getInt();p.a=h.getInt();p.b=h.getInt();int n=h.getInt();h.getInt();int magic=h.getInt();if(magic!=(p.cmd^-1)||n<0||n>1048576)throw new IOException("Invalid ADB frame");p.data=read(n);return p;}
 private void send(int cmd,int a,int b,byte[] data)throws Exception{int sum=0;for(byte v:data)sum+=v&255;ByteBuffer h=ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);h.putInt(cmd).putInt(a).putInt(b).putInt(data.length).putInt(sum).putInt(cmd^-1);out.write(h.array());out.write(data);out.flush();}
 LocalClient(Context c,int port)throws Exception{
  if(port<1||port>65535)throw new IOException("Invalid port");
  socket=new Socket();
  try{
   socket.connect(new InetSocketAddress("127.0.0.1",port),4000);socket.setSoTimeout(8000);in=socket.getInputStream();out=socket.getOutputStream();
   send(CNXN,0x01000001,1048576,"host::\0".getBytes(StandardCharsets.UTF_8));Packet p=recv();
   if(p.cmd!=STLS)throw new IOException("Expected TLS ADB endpoint");
   send(STLS,0x01000000,0,new byte[0]);
   final PrivateKey key=KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes(new File(c.getFilesDir(),"client-key.der"))));
   final X509Certificate cert=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new FileInputStream(new File(c.getFilesDir(),"client.pem")));
   X509ExtendedKeyManager km=new X509ExtendedKeyManager(){
    public String[] getClientAliases(String t,java.security.Principal[] i){return new String[]{"local"};}
    public String chooseClientAlias(String[] t,java.security.Principal[] i,Socket s){return "local";}
    public String chooseEngineClientAlias(String[] t,java.security.Principal[] i,SSLEngine s){return "local";}
    public String[] getServerAliases(String t,java.security.Principal[] i){return null;}
    public String chooseServerAlias(String t,java.security.Principal[] i,Socket s){return null;}
    public X509Certificate[] getCertificateChain(String a){return new X509Certificate[]{cert};}
    public PrivateKey getPrivateKey(String a){return key;}
   };
   // ADB server certificates are self-signed. The destination is hard-coded loopback;
   // this client never connects to addresses received over discovery.
   TrustManager tm=new X509TrustManager(){public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}public void checkClientTrusted(X509Certificate[] c,String a){}public void checkServerTrusted(X509Certificate[] c,String a){}};
   SSLContext ssl=SSLContext.getInstance("TLSv1.3");ssl.init(new KeyManager[]{km},new TrustManager[]{tm},new SecureRandom());
   SSLSocket tls=(SSLSocket)ssl.getSocketFactory().createSocket(socket,"127.0.0.1",port,true);socket=tls;tls.setUseClientMode(true);tls.setSoTimeout(8000);tls.startHandshake();in=tls.getInputStream();out=tls.getOutputStream();
   p=recv();if(p.cmd!=CNXN)throw new IOException("ADB handshake failed");
  }catch(Exception e){close();throw e;}
 }
 String check()throws Exception{
  send(OPEN,1,0,"shell:id; getprop ro.serialno; echo USB_CONFIG; getprop sys.usb.config; echo USB_STATE; getprop sys.usb.state\0".getBytes(StandardCharsets.UTF_8));ByteArrayOutputStream result=new ByteArrayOutputStream();
  for(int i=0;i<100;i++){Packet p=recv();if(p.cmd==CLSE)return result.toString("UTF-8");if(p.b!=1)throw new IOException("Unexpected stream");if(p.cmd==WRTE){if(result.size()+p.data.length>16384)throw new IOException("Output too long");result.write(p.data);send(OKAY,1,p.a,new byte[0]);}else if(p.cmd!=OKAY)throw new IOException("Unexpected ADB message");}
  throw new IOException("No completion");
 }
 public void close(){try{if(socket!=null)socket.close();}catch(IOException ignored){}}
}
