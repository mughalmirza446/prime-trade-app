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
        PrimeSportsGamesView.Ball at60=ball(250f,250f,8f,0f,false);
        PrimeSportsGamesView.Ball at120=ball(250f,250f,8f,0f,false);
        PrimeSnookerPhysicsEngine engine60=new PrimeSnookerPhysicsEngine();
        PrimeSnookerPhysicsEngine engine120=new PrimeSnookerPhysicsEngine();
        engine60.reset(java.util.Collections.singletonList(at60));
        engine120.reset(java.util.Collections.singletonList(at120));

        for(int i=0;i<60;i++) tick(engine60,java.util.Collections.singletonList(at60),1f/60f);
        for(int i=0;i<120;i++) tick(engine120,java.util.Collections.singletonList(at120),1f/120f);

        assertEquals(at60.x,at120.x,.25f);
        assertEquals(at60.vx,at120.vx,.02f);
    }

    @Test
    public void equalMassCollisionTransfersForwardMomentum() {
        PrimeSportsGamesView.Ball first=ball(100f,250f,5f,0f,false);
        PrimeSportsGamesView.Ball second=ball(122f,250f,0f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(first);balls.add(second);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        for(int i=0;i<10;i++) tick(engine,balls,1f/120f);

        assertTrue("The struck ball should receive forward velocity.",second.vx>0f);
        assertTrue("The cue-side ball should lose forward speed.",first.vx<second.vx);
    }

    @Test
    public void elasticCollisionDoesNotCreateKineticEnergy() {
        PrimeSportsGamesView.Ball first=ball(100f,250f,5f,0f,false);
        PrimeSportsGamesView.Ball second=ball(122f,250f,-1f,0f,false);
        ArrayList<PrimeSportsGamesView.Ball> balls=new ArrayList<>();
        balls.add(first);balls.add(second);
        float before=first.vx*first.vx+second.vx*second.vx;
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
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
        PrimeSportsGamesView.Ball object=ball(300f,240f,9f,2f,false);
        List<PrimeSportsGamesView.Ball> balls=java.util.Collections.singletonList(object);
        PrimeSnookerPhysicsEngine engine=new PrimeSnookerPhysicsEngine();
        engine.reset(balls);
        PrimeSnookerPhysicsEngine.FrameResult result=tick(engine,balls,4f);

        assertTrue(result.simulationSteps<=PrimeSnookerPhysicsEngine.MAX_STEPS_PER_FRAME);
        assertTrue(result.simulationSteps>0);
    }
}
