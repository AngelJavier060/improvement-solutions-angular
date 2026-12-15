package com.improvementsolutions.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Filtro que intercepta las solicitudes HTTP y valida el token JWT
 */
@Component
public class JwtAuthenticationFilter extends org.springframework.web.filter.OncePerRequestFilter {
      private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);    
    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private CustomUserDetailsService userDetailsService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        String path = request.getServletPath();
        logger.debug("Verificando filtro para ruta: {}", path);

        // /api/public no se omite: si el administrador ya inició sesión, el token
        // tiene que aplicarse. Si se omite, el catálogo responde 401 y la pantalla
        // queda en "Error al cargar los datos".
        return path.startsWith("/api/auth/") ||
               path.equals("/health") ||
               path.equals("/api/health") ||
               path.startsWith("/actuator/") ||
               path.equals("/error") ||
               request.getMethod().equals("OPTIONS");
    }    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String jwt = parseJwt(request);
            logger.debug("Token JWT encontrado: {}", jwt != null ? "Sí" : "No");

            if (jwt != null && jwtTokenProvider.validateToken(jwt)) {
                String username = jwtTokenProvider.getUsernameFromToken(jwt);
                logger.debug("Usuario del token: {}", username);
                try {
                    UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                    UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    logger.debug("Usuario autenticado correctamente: {}", username);
                } catch (Exception loadError) {
                    // El token es válido. Un fallo al leer el usuario (carga, base) no debe
                    // cerrar la sesión de nadie: se responde como servicio no disponible.
                    logger.error("No se pudo cargar el usuario del token: {}", loadError.getMessage());
                    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"message\":\"Servicio ocupado. Reintente.\"}");
                    return;
                }
            } else if (jwt != null) {
                String path = request.getServletPath() == null ? "" : request.getServletPath();
                if (path.startsWith("/api/public/")) {
                    logger.debug("Token inválido en ruta pública; se sigue sin sesión");
                    SecurityContextHolder.clearContext();
                } else {
                    logger.debug("Token JWT inválido");
                    response.setHeader("X-Auth-Error", "invalid-token");
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"message\":\"Token JWT inválido\"}");
                    return;
                }
            }
        } catch (Exception e) {
            logger.error("Error procesando autenticación JWT: {}", e.getMessage());
            SecurityContextHolder.clearContext();
            if (parseJwt(request) != null) {
                response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                return;
            }
        }

        // Asegurar que siempre se continúe con la cadena de filtros
        filterChain.doFilter(request, response);
    }

    private String parseJwt(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");
        logger.debug("Header de autorización: {}", headerAuth);

        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            return headerAuth.substring(7);
        }

        return null;
    }
}
