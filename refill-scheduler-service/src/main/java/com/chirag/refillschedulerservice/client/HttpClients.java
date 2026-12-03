package com.chirag.refillschedulerservice.client;

import com.chirag.refillschedulerservice.client.DueClient.DuePage;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderCall;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderOutcome;
import com.chirag.refillschedulerservice.client.NotificationClient.ReminderRejectedException;
import com.chirag.refillschedulerservice.client.PharmacyClient.PharmacyInfo;
import com.chirag.refillschedulerservice.client.ServiceHttp.Reply;
import com.chirag.refillschedulerservice.exception.ServiceUnavailableException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

// The three real clients. Each is a thin layer over ServiceHttp: build the URL, read the JSON, judge the status.
public final class HttpClients {

    private static final ObjectMapper JSON = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private HttpClients() {
    }

    private static <T> T read(ServiceHttp http, Reply reply, Class<T> type) {
        try {
            return JSON.readValue(reply.body(), type);
        } catch (JsonProcessingException e) {
            throw new ServiceUnavailableException(http.name() + " sent an answer that cannot be read", e);
        }
    }

    public static class Due implements DueClient {
        private final ServiceHttp http;

        public Due(ServiceHttp http) {
            this.http = http;
        }

        @Override
        public DuePage findDue(LocalDate from, LocalDate to, int page, int size) {
            Reply reply = http.get("/api/v1/prescriptions/due?from=" + from + "&to=" + to + "&page=" + page + "&size=" + size);
            if (!reply.ok()) {
                throw new ServiceUnavailableException(http.name() + " answered " + reply.status() + " to the due-prescriptions request");
            }
            return read(http, reply, DuePage.class);
        }
    }

    public static class Pharmacies implements PharmacyClient {
        private final ServiceHttp http;

        public Pharmacies(ServiceHttp http) {
            this.http = http;
        }

        @Override
        public Optional<PharmacyInfo> find(UUID pharmacyId) {
            Reply reply = http.get("/api/v1/pharmacies/" + pharmacyId);
            if (reply.status() == 404) {
                return Optional.empty();
            }
            if (!reply.ok()) {
                throw new ServiceUnavailableException(http.name() + " answered " + reply.status() + " for pharmacy " + pharmacyId);
            }
            return Optional.of(read(http, reply, PharmacyInfo.class));
        }
    }

    public static class Notifications implements NotificationClient {
        private final ServiceHttp http;

        public Notifications(ServiceHttp http) {
            this.http = http;
        }

        @Override
        public ReminderOutcome remind(ReminderCall call) {
            String body;
            try {
                body = JSON.writeValueAsString(call);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("The reminder could not be turned into JSON", e);
            }
            Reply reply = http.postJson("/internal/notifications/reminders", body);
            if (reply.ok()) {
                return read(http, reply, ReminderOutcome.class);
            }
            // 503 from notification-service means patient-service is down, so this is "not available" too.
            if (reply.status() >= 500 || reply.status() == 401 || reply.status() == 403) {
                throw new ServiceUnavailableException(http.name() + " answered " + reply.status());
            }
            throw new ReminderRejectedException(http.name() + " refused the reminder (" + reply.status() + ")");
        }
    }
}
