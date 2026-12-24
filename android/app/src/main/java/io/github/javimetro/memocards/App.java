package io.github.javimetro.memocards;

public class App extends android.app.Application {
    @Override public void onCreate() { super.onCreate(); if (Store.get(this).connected()) SyncJob.regular(this); }
}
