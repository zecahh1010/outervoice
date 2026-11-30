package com.zecadev.outervoice;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Two bounded UTF-8 files; records survive app restart and rotation preserves complete lines. */
final class DiagnosticRingStore {
    private final File current,previous;private final int limit;
    DiagnosticRingStore(File directory,int bytes)throws IOException{
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cannot create diagnostics directory");
        current=new File(directory,"bluetooth-current.jsonl");previous=new File(directory,"bluetooth-previous.jsonl");limit=bytes;
    }
    synchronized void append(String line)throws IOException{
        byte[] bytes=(line+"\n").getBytes(StandardCharsets.UTF_8);
        if(bytes.length>limit)throw new IOException("Diagnostic entry exceeds rotation limit");
        if(current.length()+bytes.length>limit){
            if(previous.exists()&&!previous.delete())throw new IOException("Cannot rotate diagnostics backup");
            if(current.exists()&&!current.renameTo(previous))throw new IOException("Cannot rotate diagnostics");
        }
        try(FileOutputStream out=new FileOutputStream(current,true)){out.write(bytes);}
    }
    synchronized String read()throws IOException{return readFile(previous)+readFile(current);}
    private String readFile(File file)throws IOException{
        if(!file.isFile())return "";
        try(FileInputStream in=new FileInputStream(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n,total=0;while((n=in.read(buffer))>0){total+=n;if(total>limit)throw new IOException("Diagnostic file exceeds bound");out.write(buffer,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
}
