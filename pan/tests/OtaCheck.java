package com.github.shariest.g70.dashboard;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import com.github.shariest.g70.carplayhub.usb.UsbBundle;
import static com.github.shariest.g70.dashboard.ReleaseFile.*;

/** No internet. The ZIP headers and signed manifest of a 0.0.1 bundle, no APK payload: scripts/usb_update.py over the two
 * manifest-only APKs in tests/fixtures, signed with the fork's update key (UsbUpdateKey holds its public half). */
public final class OtaCheck {
    static final Stop GO=new Stop(){public boolean stopped(){return false;}};
    interface Attempt{void run()throws Exception;}
    private static void rejects(Attempt action)throws Exception{
        try{action.run();throw new AssertionError("unexpected acceptance");}catch(IOException expected){}
    }
    private static void reply(String status,String fields,String body)throws Exception{
        ByteArrayInputStream stream=new ByteArrayInputStream(("HTTP/1.1 "+status+"\r\n"+fields+"\r\n\r\n"+body).getBytes("US-ASCII"));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        final int length=stream.available();
        InternetUsage usage=new InternetUsage();
        ReleaseHttp.response(new BufferedInputStream(usage.count(stream,107)),10,3,out,GO);
        assert Arrays.equals(usage.snapshot(),new long[]{length,107});
        assert "abc".equals(out.toString("US-ASCII"));
    }
    private static void usageCheck()throws Exception{
        java.net.URL url=new java.net.URL("https://github.com/abc?q=test");
        String headers="GET /abc?q=test HTTP/1.1\r\nHost: github.com\r\nRange: bytes=1-2\r\n"
            +"User-Agent: G70-Dashboard\r\nAccept: */*\r\n\r\n";
        assert ReleaseHttp.requestBytes(url,"1-2")==headers.getBytes("US-ASCII").length;
        InternetUsage first=new InternetUsage(),second=new InternetUsage();
        assert first.count(new ByteArrayInputStream(new byte[0]),100).read()==-1;
        assert Arrays.equals(first.snapshot(),new long[]{0,0});
        byte[] input={0,1,2,3,4};
        InputStream in=first.count(new ByteArrayInputStream(input),96);
        assert in.read()==0;
        assert in.read(new byte[4],1,2)==2;
        assert Arrays.equals(first.snapshot(),new long[]{3,96});
        // A final read on a stale download must never enter the new connection.
        assert second.count(new ByteArrayInputStream(input),118).read(new byte[6])==5;
        assert in.read(new byte[4])==2&&in.read()==-1;
        assert Arrays.equals(second.snapshot(),new long[]{5,118});
        first.count(new ByteArrayInputStream(input),103).read();
        assert Arrays.equals(first.snapshot(),new long[]{6,199});
        assert InternetUsage.format(0).equals("0 B");
        assert InternetUsage.format(2310).equals("2.3 KB");
        assert InternetUsage.format(999999).equals("1.00 MB");
        assert InternetUsage.format(3000000000L).equals("3.00 GB");
        System.out.println("OK: per-link app traffic, GET headers, partial reads, reset and units");
    }
    public static void main(String[] args)throws Exception{
        usageCheck();
        final byte[] prefix=Arrays.copyOf(java.util.Base64.getMimeDecoder().decode(Files.readAllBytes(Paths.get(args[0]))),PREFIX);
        final ReleaseFile release=latest(new Source(){
            public void get(String tag,long at,int n,OutputStream out,Stop stop)throws Exception{
                assert tag==null&&at==0&&n==4096;out.write(prefix);
            }
        },GO);
        assert "0.0.1".equals(release.bundle.release);
        final UsbBundle.App dash=release.bundle.apps.get(0),hub=release.bundle.apps.get(1);
        List<UsbBundle.App> order=new ArrayList<UsbBundle.App>(release.bundle.apps);
        List<Integer> installed=Arrays.asList(39,21);
        InstallOrder.selfLast(order,installed);
        InstallOrder.selfLast(order,installed);
        assert order.get(0)==hub&&order.get(1)==dash&&installed.equals(Arrays.asList(21,39));
        assert release.offset(dash)==776&&release.offset(hub)==1483;
        assert UsbBundle.newer(dash,39)&&UsbBundle.newer(hub,21);
        assert !UsbBundle.newer(dash,45)&&!UsbBundle.newer(dash,46)&&!UsbBundle.newer(hub,0);
        for(final int pos:new int[]{0,8,25,30,67,508,741})rejects(new Attempt(){public void run()throws Exception{
            byte[] bad=prefix.clone();bad[pos]^=1;parse(bad);
        }});
        // the address GitHub gave for this repository's v0.0.3 bundle, written out so the check does not just repeat REPO_ID
        final String cdn="https://release-assets.githubusercontent.com/github-production-release-asset/1500003345/fd4146bf-d248-4647-bf29-8a57a7de0a08?token=test";
        ReleaseHttp.asset(cdn);
        for(final String bad:new String[]{cdn.replace("https","http"),cdn.replace("1500003345","0"),cdn.replace("1500003345","1499236154"),
            cdn.replace(".com/",".com.evil/"),cdn.replace(".com/",".com@evil/"),cdn+"#test",cdn+"\n"})
            rejects(new Attempt(){public void run()throws Exception{ReleaseHttp.asset(bad);}});
        assert ReleaseHttp.version(ReleaseHttp.BASE+"download/v1.18.1"+ReleaseHttp.ASSET).equals("1.18.1");
        rejects(new Attempt(){public void run()throws Exception{ReleaseHttp.version(ReleaseHttp.BASE+"download/test"+ReleaseHttp.ASSET);}});
        reply("206 Partial Content","Content-Range: bytes 10-12/14\r\nContent-Length: 3","abc");
        for(final String bad:new String[]{"Content-Range: bytes 0-2/14","Content-Range: bytes 10-12/11",
            "Content-Range: bytes 10-12/14\r\nContent-Length: 5","Content-Range: bytes 10-12/14\r\nContent-Range: bytes 10-12/14"})
            rejects(new Attempt(){public void run()throws Exception{reply("206",bad,"abc");}});
        rejects(new Attempt(){public void run()throws Exception{reply("200","Content-Range: bytes 10-12/14","abc");}});
        rejects(new Attempt(){public void run()throws Exception{reply("206","Content-Range: bytes 10-12/14","abcd");}});
        final File root=Files.createTempDirectory("ota-test").toFile();
        final File dir=release.prepare(root);
        final Meter meter=new Meter(){public void received(long n){assert n>=0&&n<=hub.bytes;}};
        final File part=new File(dir,hub.file+".part");
        final int[] count={0};
        final Source partial=new Source(){public void get(String tag,long at,int length,OutputStream out,Stop stop)throws Exception{
            assert release.bundle.release.equals(tag);
            if(count[0]++==0){
                assert at==1483L&&length==hub.bytes;
                out.write(new byte[300]);throw new EOFException();
            }
            assert at==1483L+300&&length==hub.bytes-300;
            out.write(new byte[length]);
        }};
        try{
            Attempt get=new Attempt(){public void run()throws Exception{release.download(partial,dir,hub,GO,meter);}};
            rejects(get);assert part.length()==300;
            rejects(get);assert !part.exists()&&!new File(dir,hub.file).exists();
            rejects(new Attempt(){public void run()throws Exception{
                release.download(partial,dir,hub,new Stop(){public boolean stopped(){return true;}},meter);
            }});
            assert count[0]==2;
        }finally{clean(root,null);assert root.delete();}
        System.out.println("OK: signed 4 KiB index, upgrade filter, redirect hosts, exact byte ranges, pause/resume, bad SHA, cancellation");
    }
}
