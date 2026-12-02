package com.uniapp.common.model;

import java.util.List;

// The one place that lists the valid tracks and semesters.
// Track names must be spelled exactly as they are in the users collection,
// because announcement matching is an exact string comparison.
public class Catalog {

    public static final List<String> TRACKS = List.of("Software Engineering", "Data Science");

    public static final List<Integer> SEMESTERS = List.of(1, 2, 3, 4);
}