package com.geolab.worldgen.v5.e2e.contract;

/**
 * Thrown when an interface contract target is not yet present on the runtime classpath.
 * Allows test suites to catch and record PENDING_IMPLEMENTATION cleanly.
 */
public class ContractUnimplementedException extends RuntimeException {
    private final String targetClassName;
    private final String targetMethodOrFeature;

    public ContractUnimplementedException(String targetClassName, String targetMethodOrFeature) {
        super(String.format("Contract target unimplemented: %s%s",
                targetClassName,
                targetMethodOrFeature != null ? " :: " + targetMethodOrFeature : ""));
        this.targetClassName = targetClassName;
        this.targetMethodOrFeature = targetMethodOrFeature;
    }

    public ContractUnimplementedException(String targetClassName, String targetMethodOrFeature, Throwable cause) {
        super(String.format("Contract target unimplemented: %s%s (cause: %s)",
                targetClassName,
                targetMethodOrFeature != null ? " :: " + targetMethodOrFeature : "",
                cause.getMessage()), cause);
        this.targetClassName = targetClassName;
        this.targetMethodOrFeature = targetMethodOrFeature;
    }

    public String getTargetClassName() {
        return targetClassName;
    }

    public String getTargetMethodOrFeature() {
        return targetMethodOrFeature;
    }
}
