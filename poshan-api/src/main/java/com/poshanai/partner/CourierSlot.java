package com.poshanai.partner;

import com.poshanai.servicearea.DeliveryWindow;
import java.time.DayOfWeek;
import java.util.UUID;

/** @param weekday the weekday of the service day, also for the evening before it */
public record CourierSlot(UUID areaId, DeliveryWindow window, DayOfWeek weekday) {}
