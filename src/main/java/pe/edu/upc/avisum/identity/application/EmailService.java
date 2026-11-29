package pe.edu.upc.avisum.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import pe.edu.upc.avisum.identity.domain.model.Employee;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Envia el correo de bienvenida por la API HTTP de Brevo (no usa SMTP, asi funciona en Render gratis).
 * Es asincrono y tolerante a fallos: si falla, el alta del conductor NO se revierte.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String apiKey;
    private final String senderEmail;
    private final String senderName;
    private final String appUrl;

    public EmailService(@Value("${brevo.api.key:}") String apiKey,
                        @Value("${brevo.sender.email:avisumcorp@gmail.com}") String senderEmail,
                        @Value("${brevo.sender.name:Avisum}") String senderName,
                        @Value("${avisum.mail.app-url:https://avisum-front.vercel.app}") String appUrl) {
        this.apiKey = apiKey;
        this.senderEmail = senderEmail;
        this.senderName = senderName;
        this.appUrl = appUrl;
    }

    @Async
    public void sendWelcome(Employee employee) {
        String to = employee.getEmail();
        if (to == null || to.isBlank() || apiKey == null || apiKey.isBlank()) {
            log.info("Correo de bienvenida omitido para {} (sin correo o BREVO_API_KEY sin configurar)",
                    employee.getEmployeeCode());
            return;
        }
        try {
            String text = "Hola " + employee.getFullName() + ",\n\n"
                    + "Ya fuiste registrado como conductor en Avisum.\n\n"
                    + "Tu codigo de acceso: " + employee.getEmployeeCode() + "\n"
                    + "Unidad asignada (placa): " + employee.getPlateNumber() + "\n\n"
                    + "Ingresa aqui con tu codigo: " + appUrl + "\n\n"
                    + "Si no esperabas este mensaje, ignoralo.\n\n"
                    + "Equipo Avisum";

            String json = "{\"sender\":{\"name\":" + q(senderName) + ",\"email\":" + q(senderEmail) + "},"
                    + "\"to\":[{\"email\":" + q(to) + ",\"name\":" + q(employee.getFullName()) + "}],"
                    + "\"subject\":" + q("Bienvenido a Avisum - tu codigo de acceso " + employee.getEmployeeCode()) + ","
                    + "\"textContent\":" + q(text) + "}";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(15))
                    .header("accept", "application/json")
                    .header("api-key", apiKey)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                log.warn("No se pudo enviar el correo a {}: {} - {}", to, response.statusCode(), response.body());
            } else {
                log.info("Correo de bienvenida enviado a {}", to);
            }
        } catch (Exception e) {
            log.warn("No se pudo enviar el correo a {}: {}", to, e.getMessage());
        }
    }

    /** Convierte un texto a cadena JSON (con comillas y escapes). */
    private static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}