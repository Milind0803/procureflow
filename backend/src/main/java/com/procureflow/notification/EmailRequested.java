package com.procureflow.notification;

public record EmailRequested(String to, String subject, String body) {}
