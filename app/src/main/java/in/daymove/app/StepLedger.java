package in.daymove.app;

final class StepLedger {
    // The raw counter is cumulative since boot. Never import its initial value as today's total.
    static int advance(int current, int previousRaw, int raw, boolean sameDayAndBoot) {
        if (!sameDayAndBoot || previousRaw < 0 || raw < previousRaw) return current;
        return (int)Math.min(Integer.MAX_VALUE, (long)current + raw - previousRaw);
    }
}
