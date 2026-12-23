package com.primetrade.official;

import java.util.List;

/**
 * Deterministic fixed-step 2D snooker physics.
 *
 * Velocities retain the game's historic "60 Hz world units per frame" scale;
 * every 1/120-second simulation step therefore advances half a 60 Hz frame.
 * Drag is exponentiated by elapsed time, so a 60 Hz or 120 Hz display produces
 * the same physical result. Rendering interpolates between completed steps.
 */
final class PrimeSnookerPhysicsEngine {
    static final float FIXED_STEP_SECONDS = 1f / 120f;
    static final float MAX_FRAME_SECONDS = .05f;
    static final int MAX_STEPS_PER_FRAME = 8;
    static final float ROLLING_DAMPING_AT_60_HZ = .987f;
    static final float BALL_RESTITUTION = .965f;
    static final float CUSHION_RESTITUTION = .86f;
    static final float STOP_SPEED = .15f;
    private static final float POCKET_CAPTURE_RADIUS = 27.5f;

    private float accumulator;

    static final class FrameResult {
        final int pottedCount;
        final boolean cueScratched;
        final boolean moving;
        final float interpolationAlpha;
        final int simulationSteps;

        FrameResult(int pottedCount, boolean cueScratched, boolean moving,
                    float interpolationAlpha, int simulationSteps) {
            this.pottedCount = pottedCount;
            this.cueScratched = cueScratched;
            this.moving = moving;
            this.interpolationAlpha = interpolationAlpha;
            this.simulationSteps = simulationSteps;
        }
    }

    void reset(List<PrimeSportsGamesView.Ball> balls) {
        accumulator = 0f;
        if (balls == null) return;
        for (PrimeSportsGamesView.Ball ball : balls) {
            if (ball == null) continue;
            ball.previousX = ball.x;
            ball.previousY = ball.y;
            ball.vx = 0f;
            ball.vy = 0f;
            ball.spinSide = 0f;
            ball.spinFollow = 0f;
        }
    }

    FrameResult advance(List<PrimeSportsGamesView.Ball> balls, float elapsedSeconds,
                        float left, float right, float top, float bottom,
                        float[][] pockets, float cueHomeX, float cueHomeY) {
        if (balls == null || balls.isEmpty()) {
            accumulator = 0f;
            return new FrameResult(0, false, false, 1f, 0);
        }

        float frameTime = Float.isFinite(elapsedSeconds)
                ? Math.max(0f, Math.min(MAX_FRAME_SECONDS, elapsedSeconds)) : 0f;
        accumulator += frameTime;
        int steps = 0;
        int potted = 0;
        boolean scratched = false;

        while (accumulator + 0.0000001f >= FIXED_STEP_SECONDS
                && steps < MAX_STEPS_PER_FRAME) {
            StepResult step = simulateStep(balls, left, right, top, bottom,
                    pockets, cueHomeX, cueHomeY);
            potted += step.potted;
            scratched |= step.scratched;
            accumulator -= FIXED_STEP_SECONDS;
            steps++;
        }

        // A long UI stall must not create a burst of catch-up frames on resume.
        if (steps == MAX_STEPS_PER_FRAME && accumulator >= FIXED_STEP_SECONDS) {
            accumulator = accumulator % FIXED_STEP_SECONDS;
        }

        boolean moving = hasMotion(balls);
        if (!moving) {
            accumulator = 0f;
            for (PrimeSportsGamesView.Ball ball : balls) {
                if (ball == null || ball.pocketed) continue;
                ball.previousX = ball.x;
                ball.previousY = ball.y;
            }
        }
        float alpha = moving
                ? Math.max(0f, Math.min(1f, accumulator / FIXED_STEP_SECONDS)) : 1f;
        return new FrameResult(potted, scratched, moving, alpha, steps);
    }

    private StepResult simulateStep(List<PrimeSportsGamesView.Ball> balls,
                                    float left, float right, float top, float bottom,
                                    float[][] pockets, float cueHomeX, float cueHomeY) {
        final float timeScale = FIXED_STEP_SECONDS * 60f;
        final float damping = (float) Math.pow(ROLLING_DAMPING_AT_60_HZ, timeScale);
        int potted = 0;
        boolean scratched = false;

        for (PrimeSportsGamesView.Ball ball : balls) {
            if (ball == null || ball.pocketed) continue;
            ball.previousX = ball.x;
            ball.previousY = ball.y;

            // Cue English is applied per fixed simulation step, independent of display FPS.
            float speedBeforeSpin = (float) Math.hypot(ball.vx, ball.vy);
            if (speedBeforeSpin > .05f) {
                float baseVx = ball.vx;
                float baseVy = ball.vy;
                float sideCurve = ball.spinSide * .004f * timeScale;
                float followCarry = ball.spinFollow * .006f * timeScale;
                ball.vx += (-baseVy / speedBeforeSpin) * sideCurve
                        + (baseVx / speedBeforeSpin) * followCarry;
                ball.vy += (baseVx / speedBeforeSpin) * sideCurve
                        + (baseVy / speedBeforeSpin) * followCarry;
            }
            ball.spinSide *= (float) Math.pow(.992, timeScale);
            ball.spinFollow *= (float) Math.pow(.986, timeScale);

            ball.x += ball.vx * timeScale;
            ball.y += ball.vy * timeScale;
            ball.vx *= damping;
            ball.vy *= damping;

            if (Math.abs(ball.vx) + Math.abs(ball.vy) < STOP_SPEED) {
                ball.vx = 0f;
                ball.vy = 0f;
            }

            // Inspect the full path for this fixed physics step. Fast balls can cross
            // a pocket mouth without ending the frame near the pocket centre.
            if (crossesPocketMouth(ball.previousX, ball.previousY, ball.x, ball.y,
                    pockets, POCKET_CAPTURE_RADIUS)) {
                ball.vx = 0f;
                ball.vy = 0f;
                if (ball.cue) {
                    ball.x = cueHomeX;
                    ball.y = cueHomeY;
                    ball.previousX = cueHomeX;
                    ball.previousY = cueHomeY;
                    scratched = true;
                } else {
                    ball.pocketed = true;
                    potted++;
                }
                continue;
            }

            float minX = left + ball.r;
            float maxX = right - ball.r;
            float minY = top + ball.r;
            float maxY = bottom - ball.r;
            if (ball.x < minX) {
                ball.x = minX;
                if (ball.vx < 0f) ball.vx = -ball.vx * Math.max(.72f, Math.min(.96f,
                        CUSHION_RESTITUTION + ball.spinSide * .035f));
            } else if (ball.x > maxX) {
                ball.x = maxX;
                if (ball.vx > 0f) ball.vx = -ball.vx * Math.max(.72f, Math.min(.96f,
                        CUSHION_RESTITUTION + ball.spinSide * .035f));
            }
            if (ball.y < minY) {
                ball.y = minY;
                if (ball.vy < 0f) ball.vy = -ball.vy * Math.max(.72f, Math.min(.96f,
                        CUSHION_RESTITUTION - ball.spinSide * .035f));
            } else if (ball.y > maxY) {
                ball.y = maxY;
                if (ball.vy > 0f) ball.vy = -ball.vy * Math.max(.72f, Math.min(.96f,
                        CUSHION_RESTITUTION - ball.spinSide * .035f));
            }
        }

        // Equal-mass sphere collision: conserve momentum and apply a bounded
        // restitution impulse only when the two balls are moving together.
        for (int i = 0; i < balls.size(); i++) {
            PrimeSportsGamesView.Ball a = balls.get(i);
            if (a == null || a.pocketed) continue;
            for (int j = i + 1; j < balls.size(); j++) {
                PrimeSportsGamesView.Ball b = balls.get(j);
                if (b == null || b.pocketed) continue;
                float dx = b.x - a.x;
                float dy = b.y - a.y;
                float distance = (float) Math.hypot(dx, dy);
                float minimum = a.r + b.r;
                if (distance <= 0.0001f || distance >= minimum) continue;

                float nx = dx / distance;
                float ny = dy / distance;
                float overlap = minimum - distance;
                a.x -= nx * overlap * .5f;
                a.y -= ny * overlap * .5f;
                b.x += nx * overlap * .5f;
                b.y += ny * overlap * .5f;

                float relativeNormal = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
                if (relativeNormal < 0f) {
                    float impulse = -(1f + BALL_RESTITUTION) * relativeNormal * .5f;
                    a.vx -= impulse * nx;
                    a.vy -= impulse * ny;
                    b.vx += impulse * nx;
                    b.vy += impulse * ny;
                }
            }
        }

        for (PrimeSportsGamesView.Ball ball : balls) {
            if (ball == null || ball.pocketed) continue;
            if (Math.abs(ball.vx) + Math.abs(ball.vy) < STOP_SPEED) {
                ball.vx = 0f;
                ball.vy = 0f;
            }
        }
        return new StepResult(potted, scratched);
    }

    private boolean hasMotion(List<PrimeSportsGamesView.Ball> balls) {
        for (PrimeSportsGamesView.Ball ball : balls) {
            if (ball == null || ball.pocketed) continue;
            if (Math.abs(ball.vx) + Math.abs(ball.vy) >= STOP_SPEED) return true;
        }
        return false;
    }

    private static boolean crossesPocketMouth(float fromX, float fromY,
                                                float toX, float toY,
                                                float[][] pockets, float radius) {
        if (pockets == null) return false;
        float dx = toX - fromX;
        float dy = toY - fromY;
        float lengthSquared = dx * dx + dy * dy;
        for (float[] pocket : pockets) {
            if (pocket == null || pocket.length < 2) continue;
            float t = 0f;
            if (lengthSquared > 0.000001f) {
                t = ((pocket[0] - fromX) * dx + (pocket[1] - fromY) * dy) / lengthSquared;
                t = Math.max(0f, Math.min(1f, t));
            }
            float closestX = fromX + dx * t;
            float closestY = fromY + dy * t;
            if (Math.hypot(closestX - pocket[0], closestY - pocket[1]) <= radius) return true;
        }
        return false;
    }

    private static final class StepResult {
        final int potted;
        final boolean scratched;
        StepResult(int potted, boolean scratched) {
            this.potted = potted;
            this.scratched = scratched;
        }
    }
}
