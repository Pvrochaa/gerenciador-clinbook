package com.clinicbook.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Página pública de agendamento: /c/{slug}. O JS da página lê o slug da própria URL. */
@Controller
public class PageController {

    @GetMapping("/c/{slug}")
    public String bookingPage() {
        return "forward:/book.html";
    }
}
