package com.poshanai.fulfilment;

public record HandoverBox(String code, BoxStatus status, boolean scannedByKitchen, boolean scannedByDriver) {}
