import com.android.apksig.*;import java.io.*;import java.security.*;import java.security.cert.X509Certificate;import java.util.*;
public class Sign{public static void main(String[] a)throws Exception{KeyStore k=KeyStore.getInstance("PKCS12");char[] p="prototipo".toCharArray();k.load(new FileInputStream(a[1]),p);
ApkSigner.SignerConfig c=new ApkSigner.SignerConfig.Builder("zapa",(PrivateKey)k.getKey("zapa",p),List.of((X509Certificate)k.getCertificate("zapa"))).build();
new ApkSigner.Builder(List.of(c)).setInputApk(new File(a[0])).setOutputApk(new File(a[2])).setMinSdkVersion(26).build().sign();
ApkVerifier.Result r=new ApkVerifier.Builder(new File(a[2])).build().verify();System.out.println("assinatura valida: "+r.isVerified()+" "+r.getErrors());}}
