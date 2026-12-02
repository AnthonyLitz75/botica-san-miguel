package com.farmacia.controller;

import com.farmacia.service.FragmentacionServicio;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Pantalla administrativa de demostración en vivo de fragmentación horizontal y vertical. */
@Controller
public class FragmentacionControlador {

    private final FragmentacionServicio servicio;

    public FragmentacionControlador(FragmentacionServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/fragmentacion")
    public String listar(Model model) {
        model.addAttribute("seccion", "Fragmentación");
        model.addAttribute("vista", servicio.obtenerVista());
        return "fragmentacion/listado";
    }
}
