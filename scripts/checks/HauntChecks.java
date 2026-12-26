import com.ravyx.smartvr.*;
public class HauntChecks {
    static void expect(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
    static void advance(HauntSimulation g,int ms,HandPose pose,boolean away) {
        for(int n=0;n<ms;n+=50) g.advance(Math.min(50,ms-n),pose,away);
    }
    static HauntSimulation at(HauntPhase phase) {
        HauntSimulation g=new HauntSimulation();
        g.start(); advance(g,6500,HandPose.NONE,false);
        if(phase==HauntPhase.KEY) return g;
        advance(g,600,HandPose.PINCH,false); advance(g,2200,HandPose.NONE,false);
        if(phase==HauntPhase.LOOK_AWAY) return g;
        advance(g,900,HandPose.NONE,true);
        if(phase==HauntPhase.HIDE) return g;
        advance(g,1200,HandPose.FIST,false);
        if(phase==HauntPhase.CHASE) return g;
        for(int n=0;n<6;n++) advance(g,220,n%2==0?HandPose.PALM:HandPose.FIST,false);
        return g;
    }
    public static void main(String[] args) {
        HauntSimulation idle=new HauntSimulation();
        advance(idle,1000,HandPose.PINCH,true);
        expect(idle.getPhase()==HauntPhase.READY && idle.getTime()==0,"explicit start");
        HauntSimulation g=at(HauntPhase.SEAL);
        expect(g.getPhase()==HauntPhase.SEAL && g.getHasKey(),"complete required sequence");
        advance(g,1000,HandPose.PALM,false);
        expect(g.getPhase()==HauntPhase.SAFE,"escape outcome");
        long safeTime=g.getTime();
        advance(g,1000,HandPose.NONE,false);
        expect(g.getTime()==safeTime,"safe state cannot fail later");
        for(HauntPhase phase:new HauntPhase[]{HauntPhase.KEY,HauntPhase.LOOK_AWAY,HauntPhase.HIDE,HauntPhase.CHASE,HauntPhase.SEAL}) {
            HauntSimulation failure=at(phase);
            expect(failure.getPhase()==phase,"arrive at "+phase);
            advance(failure,(int)failure.getBudget()+100,HandPose.NONE,false);
            expect(failure.getPhase()==HauntPhase.DEAD && !failure.getFailure().isEmpty(),"timeout ends tour: "+phase);
        }
        HauntSimulation key=at(HauntPhase.KEY);
        advance(key,300,HandPose.PINCH,false);
        advance(key,50,HandPose.NONE,false);
        expect(key.getHoldMs()==0 && !key.getHasKey(),"release cancels partial hold");
        HauntSimulation restored=new HauntSimulation();
        restored.restoreState(key.saveState());
        expect(restored.getPhase()==key.getPhase() && restored.getRemaining()==key.getRemaining(),"rotation restores phase and clock");
        HauntSimulation chase=at(HauntPhase.CHASE);
        advance(chase,440,HandPose.PALM,false);
        expect(chase.getRunActions()==1,"held palm cannot repeat chase step");
        advance(chase,220,HandPose.FIST,false);
        expect(chase.getRunActions()==2,"alternating pose advances chase");
        chase.reset();
        expect(chase.getPhase()==HauntPhase.READY && !chase.getHasKey() && chase.getTime()==0,"retry clears state");
        System.out.println("PASS: explicit start, escape, all five failure deadlines, interrupted hold, alternating chase gestures, restore, retry.");
    }
}
