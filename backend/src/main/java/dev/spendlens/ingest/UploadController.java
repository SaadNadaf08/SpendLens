package dev.spendlens.ingest;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.io.IOException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/uploads")
class UploadController {
    private final UploadService service;

    UploadController(UploadService service) {
        this.service = service;
    }

    @PostMapping(consumes="multipart/form-data")
    UploadService.Summary upload(@RequestParam MultipartFile file) throws IOException {
        if (file.getSize() > 5 * 1024 * 1024) throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Maximum 5 MB");
        if (!"text/csv".equalsIgnoreCase(file.getContentType()))
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Expected text/csv");
        String filename = Objects.toString(file.getOriginalFilename(), "statement.csv")
                .replaceAll("\\d{6,}", "[redacted]");
        return service.ingest(filename, file.getBytes());
    }

    @GetMapping
    List<UploadService.Summary> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    UploadService.Summary get(@PathVariable UUID id) {
        return service.get(id);
    }
}
