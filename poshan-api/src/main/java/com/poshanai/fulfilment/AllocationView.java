package com.poshanai.fulfilment;

import java.time.Instant;
import java.util.List;

/**
 * @param confirmedPortions paid meals of the week that are still to be served
 * @param allocatedPortions of these, how many a kitchen cooks or is asked to cook
 * @param openPortions of these, how many have no kitchen
 * @param decideBy when meals without a kitchen are cancelled and refunded
 */
public record AllocationView(
        long confirmedPortions,
        int allocatedPortions,
        int openPortions,
        Instant decideBy,
        List<OperatorBatchView> batches) {}
