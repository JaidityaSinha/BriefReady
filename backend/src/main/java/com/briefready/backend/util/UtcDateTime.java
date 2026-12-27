package com.briefready.backend.util;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

public final class UtcDateTime {

    private UtcDateTime() {
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}