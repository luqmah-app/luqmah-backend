package com.halalsnap.halalsnap_backend.service;

import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class EmailService {
    @Value("${SENDGRID_API_KEY}")
    private String sendgridApiKey;

    @Value("${SENDGRID_FROM_EMAIL}")
    private String fromEmail;

    public boolean sendEmail(String toEmail, String subject, String body) {
        Email from = new Email(fromEmail);
        Email to = new Email(toEmail);
        Content content = new Content("text/plain", body);
        Mail mail = new Mail(from, subject, to, content);

        SendGrid sg = new SendGrid(sendgridApiKey);
        Request request = new Request();
        try {
            request.setMethod(Method.POST);
            request.setEndpoint("mail/send");
            request.setBody(mail.build());
            Response response = sg.api(request);
            System.out.println("SendGrid status: " + response.getStatusCode());
            System.out.println("SendGrid body: " + response.getBody());
            return response.getStatusCode() >= 200 && response.getStatusCode() < 300;
        } catch (IOException e) {
            System.err.println("Email sending failed: " + e.getMessage());
            return false;
        }
    }

    public String buildManufacturerEmail(String productName, String company, List<String> flaggedIngredients) {
        StringBuilder ingredientLines = new StringBuilder();
        if (flaggedIngredients != null && !flaggedIngredients.isEmpty()) {
            for (String ingredient : flaggedIngredients) {
                ingredientLines.append("  - ").append(ingredient).append("\n");
            }
        } else {
            ingredientLines.append("  - (specific ingredients requiring clarification)\n");
        }

        String companyName = (company != null && !company.isEmpty()) ? company : "team";

        return "Dear " + companyName + " team,\n\n"
                + "We're reaching out on behalf of HalalSnap, a service that helps Muslim consumers verify the halal status of food products.\n\n"
                + "We're currently reviewing " + productName + " and would appreciate clarification on the source and processing of the following ingredient(s):\n\n"
                + ingredientLines
                + "\n"
                + "Specifically, we'd like to know whether these ingredients are derived from animal, plant, or synthetic sources, and if animal-derived, the method of processing.\n\n"
                + "Thank you for your time and transparency.\n\n"
                + "Best regards,\n"
                + "The HalalSnap Team";
    }
}