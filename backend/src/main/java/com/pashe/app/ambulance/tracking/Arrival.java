package com.pashe.app.ambulance.tracking;

import static java.lang.Math.*;

final class Arrival {
    private static final double AVERAGE_KMH = 25;

    static int minutes(double lat, double lon, double targetLat, double targetLon) {
        double a = pow(sin(toRadians(targetLat - lat) / 2), 2)
                + cos(toRadians(lat)) * cos(toRadians(targetLat))
                * pow(sin(toRadians(targetLon - lon) / 2), 2);
        double km = 12742 * asin(sqrt(min(1, a)));
        return (int) ceil(km * 60 / AVERAGE_KMH);
    }
}
