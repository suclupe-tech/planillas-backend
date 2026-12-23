package com.planillapro.backend.plataforma;

import com.planillapro.backend.empresa.Empresa;
import com.planillapro.backend.empresa.EmpresaRepository;
import com.planillapro.backend.plataforma.dto.AltaEmpresaRequestDTO;
import com.planillapro.backend.plataforma.dto.EmpresaClienteDTO;
import com.planillapro.backend.plataforma.dto.ResumenPlataformaDTO;
import com.planillapro.backend.rol.RolRepository;
import com.planillapro.backend.security.AuthenticatedUserService;
import com.planillapro.backend.shared.exception.BusinessException;
import com.planillapro.backend.shared.exception.ResourceNotFoundException;
import com.planillapro.backend.trabajador.TrabajadorRepository;
import com.planillapro.backend.usuario.Usuario;
import com.planillapro.backend.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planillapro.backend.cuenta.PoliticaPassword;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Panel del operador del SaaS (SUPER_ADMIN): ve las empresas clientes, da de alta
 * una empresa con su primer administrador y puede suspenderla o reactivarla.
 * La empresa del propio operador (la plataforma) no aparece como cliente.
 */
@Service
public class PlataformaService {

    static final String ADMIN_EMPRESA = "ADMIN_EMPRESA";

    private final EmpresaRepository empresaRepository;
    private final UsuarioRepository usuarioRepository;
    private final TrabajadorRepository trabajadorRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticatedUserService authenticatedUserService;
    private final int maxEmpresas;
    private final List<String> rucsProtegidos;

    public PlataformaService(EmpresaRepository empresaRepository,
                             UsuarioRepository usuarioRepository,
                             TrabajadorRepository trabajadorRepository,
                             RolRepository rolRepository,
                             PasswordEncoder passwordEncoder,
                             AuthenticatedUserService authenticatedUserService,
                             @Value("${app.plataforma.max-empresas:0}") int maxEmpresas,
                             @Value("${app.plataforma.rucs-protegidos:}") List<String> rucsProtegidos) {
        this.empresaRepository = empresaRepository;
        this.usuarioRepository = usuarioRepository;
        this.trabajadorRepository = trabajadorRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticatedUserService = authenticatedUserService;
        this.maxEmpresas = maxEmpresas;
        this.rucsProtegidos = rucsProtegidos;
    }

    public ResumenPlataformaDTO listar() {
        Long propia = authenticatedUserService.obtenerEmpresaIdActual();
        List<EmpresaClienteDTO> empresas = empresaRepository.findAll().stream()
                .filter(e -> !e.getId().equals(propia))
                .sorted(Comparator.comparing(Empresa::getId).reversed())
                .map(this::convertir)
                .toList();
        return new ResumenPlataformaDTO(empresas, maxEmpresas > 0 ? maxEmpresas : null);
    }

    @Transactional
    public EmpresaClienteDTO crear(AltaEmpresaRequestDTO request) {
        if (maxEmpresas > 0 && empresaRepository.count() - 1 >= maxEmpresas) {
            throw new BusinessException("Este entorno permite hasta " + maxEmpresas
                    + " empresas clientes. En la demo se borran solas cuando el servidor se reinicia.");
        }
        if (empresaRepository.existsByRuc(request.ruc())) {
            throw new BusinessException("Ya existe una empresa registrada con ese RUC");
        }
        String email = Usuario.normalizarEmail(request.adminEmail());
        if (usuarioRepository.existsByEmail(email)) {
            throw new BusinessException("Ya existe un usuario con el email " + email);
        }
        PoliticaPassword.validar(request.adminPassword(), email, request.adminNombres(), request.adminApellidos());

        Empresa empresa = new Empresa();
        empresa.setRuc(request.ruc());
        empresa.setRazonSocial(request.razonSocial().trim());
        empresa.setNombreComercial(vacioANull(request.nombreComercial()));
        empresa.setRegimenLaboral(request.regimenLaboral());
        empresa.setEstado("ACTIVA");
        empresa = empresaRepository.save(empresa);

        Usuario admin = new Usuario();
        admin.setEmpresa(empresa);
        admin.setRol(rolRepository.findByNombre(ADMIN_EMPRESA)
                .orElseThrow(() -> new ResourceNotFoundException("Rol ADMIN_EMPRESA no encontrado")));
        admin.setNombres(request.adminNombres().trim());
        admin.setApellidos(request.adminApellidos().trim());
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode(request.adminPassword()));
        admin.setEstado("ACTIVO");
        // El operador conoce la contraseña inicial: el administrador debe cambiarla al ingresar.
        admin.setDebeCambiarPassword(true);
        usuarioRepository.save(admin);

        return convertir(empresa);
    }

    @Transactional
    public EmpresaClienteDTO cambiarEstado(Long id, String estado) {
        Empresa empresa = empresaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa no encontrada"));

        if ("SUSPENDIDA".equals(estado)) {
            if (empresa.getId().equals(authenticatedUserService.obtenerEmpresaIdActual())) {
                throw new BusinessException("No puedes suspender la empresa de la plataforma");
            }
            if (rucsProtegidos.contains(empresa.getRuc())) {
                throw new BusinessException("Esta empresa está protegida y no se puede suspender"
                        + " (es la empresa que usan los visitantes de la demo)");
            }
        }

        empresa.setEstado(estado);
        return convertir(empresaRepository.save(empresa));
    }

    private EmpresaClienteDTO convertir(Empresa e) {
        String adminEmail = usuarioRepository.findFirstByEmpresaIdAndRolNombreOrderByIdAsc(e.getId(), ADMIN_EMPRESA)
                .map(Usuario::getEmail)
                .orElse(null);
        return new EmpresaClienteDTO(
                e.getId(), e.getRuc(), e.getRazonSocial(), e.getNombreComercial(), e.getRegimenLaboral(),
                e.getEstado(), e.getCreatedAt(),
                trabajadorRepository.countByEmpresaIdAndEstado(e.getId(), "ACTIVO"),
                usuarioRepository.countByEmpresaId(e.getId()),
                adminEmail,
                rucsProtegidos.contains(e.getRuc()));
    }

    private static String vacioANull(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
