package com.jlearning.core.support;

import com.jlearning.core.embedding.port.VectorSearch;

import java.util.ArrayList;
import java.util.List;

/** Returns canned matches and records what it was asked. */
public class FakeVectorSearch implements VectorSearch {

    public final List<VectorMatch> matches = new ArrayList<>();
    public VectorIndexStatus status = VectorIndexStatus.READY;
    public float[] lastVector;
    public String lastModel;
    public int lastLimit;
    public VectorFilter lastFilter;

    @Override
    public List<VectorMatch> nearest(float[] queryVector, String model, int limit, VectorFilter filter) {
        lastVector = queryVector;
        lastModel = model;
        lastLimit = limit;
        lastFilter = filter;
        return matches.stream().limit(limit).toList();
    }

    @Override
    public VectorIndexStatus indexStatus() {
        return status;
    }
}
