package io.terslenk.grapple.energy;

/**
 * One player's energy. Pure state with no server access, so it is unit-tested directly
 * (see {@code EnergyPoolTest}).
 *
 * <p>Time is measured in server ticks, supplied by the caller. Spending energy pauses
 * regeneration for {@code regenDelayTicks}, so energy can't be spent and regained in the same
 * breath.
 */
public final class EnergyPool {

    private double value;
    /** Tick energy was last spent; far in the past initially so regen starts immediately. */
    private long lastSpentTick = Long.MIN_VALUE / 2;

    public EnergyPool(double value) {
        this.value = Math.max(0, value);
    }

    public double value() {
        return value;
    }

    /** Energy as a fraction of {@code max}, in [0, 1]. */
    public double fraction(double max) {
        return Math.clamp(value / max, 0.0, 1.0);
    }

    public boolean isEmpty() {
        return value <= 0;
    }

    /**
     * Spends {@code cost}, or whatever is left if that's less. Used for continuous costs such as
     * reeling, where the last bit of energy should still buy one last tick.
     *
     * @return false if the pool was already empty (nothing was spent)
     */
    public boolean drain(double cost, long now) {
        if (isEmpty()) {
            return false;
        }
        if (cost > 0) {
            value = Math.max(0, value - cost);
            lastSpentTick = now;
        }
        return true;
    }

    /**
     * Spends exactly {@code cost} if available. Used for one-off costs such as firing.
     *
     * @return false (and spends nothing) if there isn't enough energy
     */
    public boolean trySpend(double cost, long now) {
        if (cost <= 0) {
            return true;
        }
        if (value < cost) {
            return false;
        }
        value -= cost;
        lastSpentTick = now;
        return true;
    }

    /** Regenerates one tick's worth of energy, unless energy was spent too recently. */
    public void regen(long now, double perTick, int delayTicks, double max) {
        if (now - lastSpentTick < delayTicks) {
            return;
        }
        value = Math.min(max, value + perTick);
    }

    /** Caps the value to {@code max}, e.g. after the configured maximum was lowered. */
    public void clamp(double max) {
        value = Math.clamp(value, 0.0, max);
    }
}
