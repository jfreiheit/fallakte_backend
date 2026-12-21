package de.htwberlin.fallakte.auth;

import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.Fehler;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Macht den geprüften {@link TokenInhalt} als Parameter in Controllern verfügbar:
 * {@code public X methode(TokenInhalt angemeldet)}.
 *
 * <p>Fehlt er (Pfad nicht vom {@link AuthFilter} geschützt), antwortet die Anfrage mit 401 – ein Controller kann
 * also nie versehentlich ohne Anmeldung laufen.
 */
@Configuration(proxyBeanMethods = false)
public class AngemeldetResolver implements HandlerMethodArgumentResolver, WebMvcConfigurer {

    /** Wird von Spring erzeugt. */
    public AngemeldetResolver() {
        // keine Initialisierung nötig
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == TokenInhalt.class;
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav, NativeWebRequest request,
            WebDataBinderFactory binder) {
        Object inhalt = request.getAttribute(AuthFilter.ATTRIBUT, RequestAttributes.SCOPE_REQUEST);
        if (inhalt == null) {
            throw new ApiFehler(HttpStatus.UNAUTHORIZED, Fehler.NICHT_AUTHENTIFIZIERT);
        }
        return inhalt;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(this);
    }
}
