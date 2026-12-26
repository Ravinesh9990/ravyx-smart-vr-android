import com.ravyx.smartvr.*;
public class RangeChecks {
    static void expect(boolean value, String message) { if (!value) throw new AssertionError(message); }
    static void advance(RangeSimulation game, int ms) { for (int n = 0; n < ms; n += 50) game.advance(Math.min(50, ms-n)); }
    public static void main(String[] args) {
        RangeSimulation game = new RangeSimulation();
        RangeBounds bot = game.bounds(game.getBots().get(0));
        expect(game.fire(new RangePoint(bot.getX(), bot.getBottom()-bot.getHeight()*.5f)), "shot accepted");
        expect(game.getAmmo()==5 && game.getScore()==0, "ammo consumed without instant hit");
        advance(game,650);
        expect(game.getScore()==0 && game.getPulses().size()==1, "pulse travels before impact");
        advance(game,50);
        expect(game.getScore()==100 && game.getDefeated()==1 && game.getPulses().isEmpty(), "arrival defeats bot once");
        game.setPaused(true);
        long frozen=game.getTime();
        advance(game,1000);
        expect(game.getTime()==frozen && !game.fire(new RangePoint(0,0)) && !game.reload(), "pause freezes world and blocks actions");
        game.setPaused(false);
        expect(game.reload() && !game.fire(new RangePoint(0,0)), "reload blocks firing");
        advance(game,1550);
        expect(game.getAmmo()==5 && game.getReloading(), "ammo waits for complete reload");
        advance(game,50);
        expect(game.getAmmo()==6 && !game.getReloading(), "ammo restored after animation");
        expect(!game.reload(), "full magazine ignores reload");
        game.reset();
        for(int n=0;n<6;n++) { expect(game.fire(new RangePoint(0,0)), "shot "+n); advance(game,200); }
        expect(game.getAmmo()==0 && !game.fire(new RangePoint(0,0)), "empty magazine blocks firing");
        game.reset();
        expect(game.getAmmo()==6 && game.getScore()==0 && game.getTime()==0 && game.getPulses().isEmpty(), "reset clears round");
        System.out.println("PASS: delayed hits, scoring, pause, reload gating/timing, empty magazine, reset.");
    }
}
