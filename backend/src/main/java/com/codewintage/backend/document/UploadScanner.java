package com.codewintage.backend.document;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UploadScanner implements HealthIndicator {
    private final boolean required;private final String host;private final int port;
    public UploadScanner(@Value("${app.upload.scan-required:false}")boolean required,@Value("${app.upload.scanner-host:}")String host,@Value("${app.upload.scanner-port:3310}")int port){
        this.required=required;this.host=host;this.port=port;
    }
    @Override public Health health(){
        if(!required&&host.isBlank())return Health.up().build();
        if(host.isBlank())return Health.down().build();
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress(host,port),2000);socket.setSoTimeout(2000);
            socket.getOutputStream().write("zPING\0".getBytes(StandardCharsets.US_ASCII));socket.getOutputStream().flush();
            var out=new ByteArrayOutputStream();var in=socket.getInputStream();
            for(int c,count=0;(c=in.read())!=-1&&c!=0&&count<32;count++)out.write(c);
            return out.toString(StandardCharsets.US_ASCII).equals("PONG")?Health.up().build():Health.down().build();
        }catch(IOException ex){return Health.down().build();}
    }
    public void scan(byte[] bytes){
        if(!required&&host.isBlank())return;
        if(host.isBlank())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"File scanner unavailable");
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress(host,port),3000);socket.setSoTimeout(15000);
            var out=new DataOutputStream(socket.getOutputStream());
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            for(int i=0;i<bytes.length;i+=8192){int n=Math.min(8192,bytes.length-i);out.writeInt(n);out.write(bytes,i,n);}
            out.writeInt(0);out.flush();
            var buffer=new ByteArrayOutputStream();var in=socket.getInputStream();
            for(int c,count=0;(c=in.read())!=-1&&c!=0&&count<1024;count++)buffer.write(c);
            String result=buffer.toString(StandardCharsets.US_ASCII);
            if(result.endsWith(" FOUND"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"File rejected by security scanner");
            if(!result.endsWith(" OK"))throw new IOException("Unexpected scanner response");
        }catch(IOException ex){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"File scanner unavailable");}
    }
}
