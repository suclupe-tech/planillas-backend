package com.planillapro.backend.usuario;

import com.planillapro.backend.usuario.dto.EstadoUsuarioDTO;
import com.planillapro.backend.usuario.dto.PasswordUsuarioDTO;
import com.planillapro.backend.usuario.dto.UsuarioActualizarDTO;
import com.planillapro.backend.usuario.dto.UsuarioRequestDTO;
import com.planillapro.backend.usuario.dto.UsuarioResponseDTO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponseDTO crear(@Valid @RequestBody UsuarioRequestDTO request) {
        return usuarioService.crear(request);
    }

    @GetMapping
    public List<UsuarioResponseDTO> listar() {
        return usuarioService.listar();
    }

    @GetMapping("/{id}")
    public UsuarioResponseDTO buscarPorId(@PathVariable Long id) {
        return usuarioService.buscarPorId(id);
    }

    @PutMapping("/{id}")
    public UsuarioResponseDTO actualizar(@PathVariable Long id, @Valid @RequestBody UsuarioActualizarDTO request) {
        return usuarioService.actualizar(id, request);
    }

    @PatchMapping("/{id}/estado")
    public UsuarioResponseDTO cambiarEstado(@PathVariable Long id, @Valid @RequestBody EstadoUsuarioDTO request) {
        return usuarioService.cambiarEstado(id, request.estado());
    }

    @PutMapping("/{id}/password")
    public UsuarioResponseDTO restablecerPassword(@PathVariable Long id, @Valid @RequestBody PasswordUsuarioDTO request) {
        return usuarioService.restablecerPassword(id, request.password());
    }
}