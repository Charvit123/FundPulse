package com.fundpulse.inav.domain;

import com.fundpulse.inav.api.EstimateOperations;
import org.springframework.stereotype.Service;

@Service
class EstimateOperationsService implements EstimateOperations {

    private final EstimateJob job;
    private final ClosingEstimateJob closingJob;

    EstimateOperationsService(EstimateJob job, ClosingEstimateJob closingJob) {
        this.job = job;
        this.closingJob = closingJob;
    }

    @Override
    public String estimateNow() {
        return job.run(true).name();
    }

    @Override
    public String estimateFromCloses() {
        return closingJob.run().name();
    }
}
