package com.zecadev.outervoice;

/** Wake signals are idempotent; missed STATE_ON must never leave a pause latch set. */
final class WakeRecovery {
    private boolean pending;private long last=-1;
    void paused(){pending=true;}
    boolean pending(){return pending;}
    boolean resume(long now,boolean force){
        if(!pending&&!force)return false;
        if(!pending&&last>=0&&now-last<3000)return false;
        pending=false;last=now;return true;
    }
    static final class Observer {
        private boolean known,interactive,radio;private long elapsed,uptime;
        void reset(){known=false;}
        String sample(long e,long u,boolean lit,boolean on){
            String reason="";
            if(known&&lit){
                if(!interactive)reason="interactive_on_poll";
                else if(on&&!radio)reason="bluetooth_on_poll";
                else if((e-elapsed)-(u-uptime)>=5000)reason="deep_sleep_gap_ms="+((e-elapsed)-(u-uptime));
            }
            known=true;elapsed=e;uptime=u;interactive=lit;radio=on;return reason;
        }
    }
}
