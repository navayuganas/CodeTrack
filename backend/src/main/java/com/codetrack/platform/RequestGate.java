package com.codetrack.platform;

public interface RequestGate {

	void awaitTurn() throws InterruptedException;
}
