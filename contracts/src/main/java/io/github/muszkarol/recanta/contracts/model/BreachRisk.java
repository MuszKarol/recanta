package io.github.muszkarol.recanta.contracts.model;

/**
 * The DPO's assessment of a personal data breach: NONE means unlikely to result in a risk (no Art. 33 notification
 * needed), RISK needs an Art. 33 notification, HIGH also an Art. 34 communication to the people affected.
 */
public enum BreachRisk { NONE, RISK, HIGH }
