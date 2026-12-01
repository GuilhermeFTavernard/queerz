// demo/src/main/java/br/edu/ufersa/queerz/demo/home/controller/HomeController.java
package br.edu.ufersa.queerz.demo.home;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/")
    public String index() {
        return "redirect:/home";
    }

    @GetMapping("/home")
    public String home() {
        return "home";
    }
}