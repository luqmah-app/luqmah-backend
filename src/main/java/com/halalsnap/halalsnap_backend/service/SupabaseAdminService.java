package com.halalsnap.halalsnap_backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Calls the Supabase Auth admin API. Needs the secret service_role key, which must only ever live on the
 * server (deploy/.env), never in the app or the website.
 */
@Service
public class SupabaseAdminService {

    private final RestClient restClient = RestClient.create();

    // e.g. https://<project>.supabase.co/auth/v1 (the same value the JWT issuer check uses)
    @Value("${supabase.jwt.issuer}")
    private String authUrl;

    @Value("${supabase.service-role-key:}")
    private String serviceRoleKey;

    public boolean isConfigured() {
        return serviceRoleKey != null && !serviceRoleKey.isBlank();
    }

    /** Deletes the user's Supabase login. Throws if Supabase rejects the call. */
    public void deleteUser(String supabaseId) {
        restClient.delete()
                .uri(authUrl + "/admin/users/{id}", supabaseId)
                .header("apikey", serviceRoleKey)
                .header("Authorization", "Bearer " + serviceRoleKey)
                .retrieve()
                .toBodilessEntity();
    }
}
