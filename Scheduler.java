package com.example.nullarmy;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class Scheduler {
    private record Task(int[] left, Runnable r) {}
    private static final List<Task> TASKS = new ArrayList<>();
    public static void later(int ticks, Runnable r) { TASKS.add(new Task(new int[]{ticks}, r)); }
    public static void tick() {
        List<Runnable> due = new ArrayList<>();
        Iterator<Task> it = TASKS.iterator();
        while (it.hasNext()) { Task t = it.next(); if (--t.left()[0] <= 0) { due.add(t.r()); it.remove(); } }
        due.forEach(Runnable::run);
    }
}
