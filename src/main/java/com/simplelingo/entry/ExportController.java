package com.simplelingo.entry;

import com.simplelingo.entry.domain.EntryType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Import / export")
public class ExportController {

    private final EntryService service;

    public ExportController(EntryService service) {
        this.service = service;
    }

    @GetMapping(value = "/export.csv", produces = "text/csv")
    @Operation(summary = "Download every entry as CSV",
            description = "The first two columns are the text and its translation, and the language and the labels go along, so the file can be imported again as it is. Pictures and progress are not brought back that way: use a backup (Settings) for those.")
    public ResponseEntity<byte[]> export() {
        List<EntryView> entries = service.list();
        // the mark at the start tells spreadsheets the accents are UTF-8
        StringBuilder csv = new StringBuilder("\uFEFFfront,back,language,tags,type,state,reviews,failures\n");
        for (EntryView e : entries) {
            if (e.type() == EntryType.IMAGE) {
                continue; // its caption alone would come back as a word that was never one
            }
            csv.append(field(e.front())).append(',')
                    .append(field(e.back())).append(',')
                    .append(e.language()).append(',')
                    .append(field(String.join(",", e.tags()))).append(',')
                    .append(e.type()).append(',')
                    .append(e.state()).append(',')
                    .append(e.reviews()).append(',')
                    .append(e.failures()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("simplelingo.csv").build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String field(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
