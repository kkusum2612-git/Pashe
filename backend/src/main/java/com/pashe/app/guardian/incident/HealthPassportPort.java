package com.pashe.app.guardian.incident;
import java.util.*;
/** Optional future integration; only an explicitly approved emergency summary may be returned. */
public interface HealthPassportPort { Optional<Map<String,String>> emergencySummary(UUID careRecipient); }
