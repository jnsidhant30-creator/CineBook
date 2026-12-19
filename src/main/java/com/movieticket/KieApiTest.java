package com.movieticket;

import com.movieticket.service.KieApiService;

public class KieApiTest {

    public static void main(String[] args) {
        System.out.println("Starting KIE API Connectivity Test...");
        
        String apiKey = System.getenv("KIE_API_KEY");
        if (apiKey == null || apiKey.trim().isEmpty()) {
            System.err.println("TEST FAILED: KIE_API_KEY environment variable is not set.");
            return;
        }
        System.out.println("KIE_API_KEY environment variable is detected (length: " + apiKey.length() + ").");
        
        KieApiService kieApiService = new KieApiService();
        System.out.println("Sending test request to KIE API...");
        String result = kieApiService.testCreditEndpoint();
        
        System.out.println("\n--- KIE API Response ---");
        System.out.println(result);
        System.out.println("------------------------");
        
        if (result.startsWith("Success")) {
            System.out.println("TEST SUCCESS: Connectivity and authentication verified.");
        } else {
            System.err.println("TEST FAILED: Review the error message above.");
        }
    }
}
