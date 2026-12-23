package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class PrimeSnookerPhysicsEngineTest {
    private static final float[][] POCKETS = {
            {54f,58f},{450f,58f},{846f,58f},
            {54f,442f},{450f,442f},{846f,442f}
    };

    private PrimeSportsGamesView.Ball ball(float x, float y, float vx, float vy, boolean cue) {
        PrimeSportsGamesView.Ball ball =
                new PrimeSportsGamesView.Ball(x,y,11f,0,cue?0xFFF9F5E8:0xFFCE374B,cue);
        ball.vx=vx;
        ball.vy=vy;
        return ball;
    }

    private PrimeSnookerPhysicsEngine.FrameResult tick(PrimeSnookerPhysicsEngine engine,
            List<PrimeSportsGamesView.Ball> balls, float delta) {
        return engine.advance(balls,delta,54f,846f,58f,442f,POCKETS,210f,250f);
    }

    @Test
    public void rollingDragIsConsistentAtSixtyAndOneHundredTwentyHertz() {
        PrimeSportsGamesView.Ball at60=ball(250f,250f,0f,0f,false);
        PrimeSportsGamesView.Ball at120=ball(250f,250f,0f,0f,false);
        PrimeSnookerPhysicsEngine engine60=new PrimeSnookerPhysicsEngine();
        PrimeSnookerPhysicsEngine engine120=new PrimeSnookerPhysicsEngine();
        engine60.reset(java.util.Collections.singletonList(at60));
        engine120.reset(java.util.Collections.singletonList(at120));
        at60.vx=8f;
        at120.vx=8f;

        for(int i=0;i<60;i++) tick(engine60,java.util.Collections.singletonList(at60),1f/60f);
        for(int i=0;i<120;i++) tick(engine120,java.util.Collections.singletonList(at120),1f/120f);

        assertEquals(at60.x,at120.x,.25f);
        assertEquals(at60.vx,at120.vx,.02f);
    }

    @Test
    public void equalMassCollisionTransfersForwardMomentum() {
        PrimeSportsGamesView.Ball first=ball(100f,250f,0f,0f,false);
        PrimeSportsGamesView.Ball second=ball(122f,250f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(first);balls.add(second);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        first.vx=5f;
        second.vx=0f;
        for(int i=0;i<10;i++) tick(engine,balls,1f/120f);

        assertTrue("The struck ball should receive forward velocity.",second.vx>0f);
        assertTrue("The cue-side ball should lose forward speed.",first.vx<second.vx);
    }

    @Test
    public void elasticCollisionDoesNotCreateKineticEnergy() {
        PrimeSportsGamesView.Ball first=ball(100f,250f,0f,0f,false);
        PrimeSportsGamesView.Ball second=ball(122f,250f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(first);balls.add(second);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        first.vx=5f;
        second.vx=-1f;
        float before=first.vx*first.vx+second.vx*second.vx;
        tick(engine,balls,1f/120f);
        float after=first.vx*first.vx+second.vx*second.vx;
        assertTrue("Restitution must not add energy.",after<=before+0.01f);
    }

    @Test
    public void objectBallIsPocketedOnlyOnce() {
        PrimeSportsGamesView.Ball object=ball(54f,58f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(object);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        PrimeSnookerPhysicsEngine.FrameResult first=tick(engine,balls,1f/60f);
        PrimeSnookerPhysicsEngine.FrameResult second=tick(engine,balls,1f/60f);

        assertTrue(object.pocketed);
        assertEquals(1,first.pottedCount);
        assertEquals(0,second.pottedCount);
    }

    @Test
    public void cueScratchIsReportedAndCueBallIsRespot() {
        PrimeSportsGamesView.Ball cue=ball(54f,58f,0f,0f,true);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(cue);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        PrimeSnookerPhysicsEngine.FrameResult result=tick(engine,balls,1f/60f);

        assertTrue(result.cueScratched);
        assertFalse(cue.pocketed);
        assertEquals(210f,cue.x,.001f);
        assertEquals(250f,cue.y,.001f);
    }

    @Test
    public void delayedUiFrameIsClampedAndSimulationWorkIsBounded() {
        PrimeSportsGamesView.Ball object=ball(300f,240f,0f,0f,false);
        List<PrimeSportsGamesView.Ball> balls=java.util.Collections.singletonList(object);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        object.vx=9f;
        object.vy=2f;
        PrimeSnookerPhysicsEngine.FrameResult result=tick(engine,balls,4f);

        assertTrue(result.simulationSteps<=PrimeSnookerPhysicsEngine.MAX_STEPS_PER_FRAME);
        assertTrue(result.simulationSteps>0);
    }

    @Test
    public void sideSpinCurvesTheCueBallPath() {
        PrimeSportsGamesView.Ball plain=ball(300f,240f,0f,0f,false);
        PrimeSportsGamesView.Ball side=ball(300f,240f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> plainBalls=new ArrayList<>();
        ArrayList<PrimeSportsGamesView.Ball> sideBalls=new ArrayList<>();
        plainBalls.add(plain);sideBalls.add(side);
        PrimeSnookerPhysicsEngine plainEngine=new PrimeSnookerPhysicsEngine();
        PrimeSnookerPhysicsEngine sideEngine=new PrimeSnookerPhysicsEngine();
        plainEngine.reset(plainBalls);sideEngine.reset(sideBalls);
        plain.vx=8f;side.vx=8f;side.spinSide=1f;
        for(int i=0;i<120;i++){
            tick(plainEngine,plainBalls,1f/120f);
            tick(sideEngine,sideBalls,1f/120f);
        }
        assertTrue("Side English should create a measurable curve.",Math.abs(side.y-plain.y)>.05f);
        assertTrue("Side spin must remain bounded.",
                Math.hypot(side.vx,side.vy)<Math.hypot(plain.vx,plain.vy)+1f);
    }

    @Test
    public void followSpinAddsControlledCueBallCarry() {
        PrimeSportsGamesView.Ball plain=ball(300f,240f,0f,0f,false);
        PrimeSportsGamesView.Ball follow=ball(300f,240f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> plainBalls=new ArrayList<>();
        ArrayList<PrimeSportsGamesView.Ball> followBalls=new ArrayList<>();
        plainBalls.add(plain);followBalls.add(follow);
        PrimeSnookerPhysicsEngine plainEngine=new PrimeSnookerPhysicsEngine();
        PrimeSnookerPhysicsEngine followEngine=new PrimeSnookerPhysicsEngine();
        plainEngine.reset(plainBalls);followEngine.reset(followBalls);
        plain.vx=8f;follow.vx=8f;follow.spinFollow=1f;
        for(int i=0;i<60;i++){
            tick(plainEngine,plainBalls,1f/120f);
            tick(followEngine,followBalls,1f/120f);
        }
        assertTrue("Follow spin should add controlled carry.",
                Math.hypot(follow.vx,follow.vy)>Math.hypot(plain.vx,plain.vy));
        assertTrue("Follow spin must remain physically bounded.",follow.vx<10f);
    }
    @Test
    public void fastBallCrossingTheMiddlePocketMouthIsCaptured() {
        PrimeSportsGamesView.Ball object=ball(420f,58f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(object);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        object.vx=120f;
        PrimeSnookerPhysicsEngine.FrameResult result=engine.advance(
                balls,PrimeSnookerPhysicsEngine.FIXED_STEP_SECONDS,
                54f,846f,58f,442f,POCKETS,210f,250f);
        assertTrue("A ball crossing the pocket opening must be counted.",result.pottedCount==1);
        assertTrue("The ball must leave the playable table.",object.pocketed);
    }

    @Test
    public void fastBallCrossingTheSidePocketMouthIsCaptured() {
        PrimeSportsGamesView.Ball object=ball(450f,410f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(object);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        object.vy=120f;
        PrimeSnookerPhysicsEngine.FrameResult result=engine.advance(
                balls,PrimeSnookerPhysicsEngine.FIXED_STEP_SECONDS,
                54f,846f,58f,442f,POCKETS,210f,250f);
        assertTrue("A ball crossing the side pocket mouth must be counted.",result.pottedCount==1);
        assertTrue(object.pocketed);
    }

    @Test
    public void aBallNearButOutsideThePocketMouthIsNotCaptured() {
        PrimeSportsGamesView.Ball object=ball(420f,95f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(object);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        object.vx=120f;
        PrimeSnookerPhysicsEngine.FrameResult result=engine.advance(
                balls,PrimeSnookerPhysicsEngine.FIXED_STEP_SECONDS,
                54f,846f,58f,442f,POCKETS,210f,250f);
        assertEquals(0,result.pottedCount);
        assertFalse(object.pocketed);
    }

}
