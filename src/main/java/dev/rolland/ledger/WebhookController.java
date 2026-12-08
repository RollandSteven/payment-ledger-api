package dev.rolland.ledger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
public class WebhookController {
  record NewEndpoint(@NotBlank String url) {}
  private final WebhookEndpoints endpoints; private final WebhookDeliveries deliveries;
  public WebhookController(WebhookEndpoints e, WebhookDeliveries d) { endpoints = e; deliveries = d; }

  @PostMapping("/webhooks") @ResponseStatus(HttpStatus.CREATED)
  WebhookEndpoint register(@RequestBody @Valid NewEndpoint r) {
    if (!r.url().startsWith("http://") && !r.url().startsWith("https://")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "url must be http(s)");
    var e = new WebhookEndpoint(); e.url = r.url(); return endpoints.save(e);
  }
  @GetMapping("/webhooks/deliveries") List<WebhookDelivery> list() { return deliveries.findAll(); }
}
