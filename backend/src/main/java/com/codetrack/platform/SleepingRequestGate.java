package com.codetrack.platform;

public class SleepingRequestGate implements RequestGate {

	private final long intervalMillis;
	private long nextAllowedMillis;

	public SleepingRequestGate(java.time.Duration interval) {
		this.intervalMillis = Math.max(0, interval.toMillis());
	}

	@Override
	public synchronized void awaitTurn() throws InterruptedException {
		long now = System.currentTimeMillis();
		long wait = nextAllowedMillis - now;
		if (wait > 0) {
			Thread.sleep(wait);
		}
		nextAllowedMillis = System.currentTimeMillis() + intervalMillis;
	}
}
