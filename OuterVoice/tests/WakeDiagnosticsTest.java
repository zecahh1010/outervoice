package com.zecadev.outervoice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class WakeDiagnosticsTest {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        RecoveryPolicyTest.Clock clock=new RecoveryPolicyTest.Clock();RecoveryPolicyTest.Radio radio=new RecoveryPolicyTest.Radio(clock);BleScanLoop loop=new BleScanLoop(clock,radio);
        loop.wanted(true);clock.advance(500);loop.pause(true);
        loop.recover(10000);loop.pause(true);clock.advance(40000);
        check(!loop.scanning&&radio.on,"old wake path reproduces pause latch despite Bluetooth ON");
        loop.recover(10000);loop.pause(false);clock.advance(10500);
        check(loop.scanning&&radio.on,"clearing wake pause restores registration without toggling Bluetooth");
        WakeRecovery wake=new WakeRecovery();wake.paused();check(wake.resume(100,false),"USER_PRESENT alone recovers a pending pause");
        check(!wake.resume(110,true),"duplicate wake does not extend settlement");wake.paused();check(wake.resume(200,false),"new radio-off pause is not suppressed as a duplicate");
        WakeRecovery.Observer observer=new WakeRecovery.Observer();check(observer.sample(100,100,true,true).isEmpty(),"initial observation is not a wake");
        check(observer.sample(3600100,3600100,true,true).isEmpty(),"ordinary idle time does not cause blind scan restarts");
        check(observer.sample(3660100,3602100,true,true).startsWith("deep_sleep_gap"),"elapsed/uptime separates real suspend from idle");
        observer.sample(3662100,3604100,false,false);check(observer.sample(3664100,3606100,true,true).equals("interactive_on_poll"),"poll detects wake when screen broadcasts are lost");
        observer.sample(3666100,3608100,true,false);check(observer.sample(3668100,3610100,true,true).equals("bluetooth_on_poll"),"poll detects radio restart without STATE_ON");
        File directory=new File(args[0],"journal-"+System.nanoTime());DiagnosticRingStore store=new DiagnosticRingStore(directory,1024);
        for(int i=0;i<90;i++)store.append("{\"event\":\"休眠及喚醒\",\"n\":"+i+"}");
        DiagnosticRingStore restarted=new DiagnosticRingStore(directory,1024);String before=restarted.read();check(before.contains("\"n\":89"),"latest event survives reopening the store");
        check(before.getBytes(StandardCharsets.UTF_8).length<=2048,"history is bounded across both files");
        for(String line:before.split("\n"))check(line.startsWith("{")&&line.endsWith("}"),"rotation preserves complete Unicode records");
        try{restarted.append(String.join("",Collections.nCopies(2000,"x")));throw new AssertionError("oversized record accepted");}catch(IOException expected){}
        Thread[] writers=new Thread[4];Throwable[] failure={null};for(int t=0;t<writers.length;t++){final int id=t;writers[t]=new Thread(()->{try{for(int i=0;i<40;i++)restarted.append("{\"thread\":"+id+",\"n\":"+i+"}");}catch(Throwable e){failure[0]=e;}});writers[t].start();}for(Thread writer:writers)writer.join();
        check(failure[0]==null,"concurrent writers are serialized");restarted.append("{\"marker\":\"problem-before-toggle\"}");check(new DiagnosticRingStore(directory,1024).read().contains("problem-before-toggle"),"problem marker is retained");
        for(File file:Objects.requireNonNull(directory.listFiles())){check(file.getParentFile().equals(directory),"test cleanup stays inside its own directory");check(file.delete(),"remove test journal");}check(directory.delete(),"remove test directory");
        System.out.println("PASS missed wake/STATE_ON pause recovery, duplicate wake coalescing, suspend detection, persistent Unicode journal, rotation and concurrent writes");
    }
}
