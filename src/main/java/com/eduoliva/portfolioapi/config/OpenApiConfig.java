package com.eduoliva.portfolioapi.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Metadatos de la documentacion OpenAPI.
 * Swagger UI: /swagger-ui.html · Especificacion JSON: /v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    /** Nombre del esquema de seguridad (JWT en la cabecera Authorization). */
    public static final String BEARER_AUTH = "bearerAuth";

    public static final String TAG_AUTH = "Autenticacion";
    public static final String TAG_ACCOUNTS = "Cuentas";
    public static final String TAG_CATEGORIES = "Categorias";
    public static final String TAG_TRANSACTIONS = "Movimientos";
    public static final String TAG_RECURRING = "Recurrentes y suscripciones";
    public static final String TAG_TRANSFERS = "Traspasos";
    public static final String TAG_NET_WORTH = "Patrimonio";
    public static final String TAG_EXCHANGE_RATES = "Tipos de cambio";
    public static final String TAG_BUDGETS = "Presupuestos";
    public static final String TAG_SUMMARIES = "Resumenes mensuales";
    public static final String TAG_INVESTMENT_ASSETS = "Inversiones - Activos";
    public static final String TAG_INVESTMENT_TRANSACTIONS = "Inversiones - Operaciones";
    public static final String TAG_CRYPTO_ASSETS = "Cripto - Activos";
    public static final String TAG_CRYPTO_TRANSACTIONS = "Cripto - Operaciones";
    public static final String TAG_SYNC = "Sincronizacion";
    public static final String TAG_WALLET = "Cartera (Apple Pay)";
    public static final String TAG_GROUPS = "Grupos de movimientos";
    public static final String TAG_PLANNING = "Planificacion";

    @Bean
    public OpenAPI portfolioOpenApi() {
        return new OpenAPI()
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("Token de POST /api/auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH))
                .info(new Info()
                        .title("Portfolio API")
                        .version("0.0.1")
                        .description("""
                                API de finanzas personales: cuentas y su historico de saldos, ingresos y gastos \
                                por categoria, recurrentes y suscripciones, presupuestos mensuales, resumenes mensuales de ahorro \
                                y carteras de inversion (acciones, ETF, fondos...) y de criptomonedas.

                                **Autenticacion**: todos los endpoints salvo `POST /api/auth/login` exigen la cabecera \
                                `Authorization: Bearer <token>`, con el token que devuelve el login.

                                **Convenciones**
                                - Fechas en formato ISO: `yyyy-MM-dd` (fecha y hora: `yyyy-MM-dd'T'HH:mm:ss`).
                                - Monedas como codigo ISO de 3 letras (`EUR` por defecto).
                                - Los totales se dan en la moneda base (`app.base-currency`). Si falta el tipo de cambio de una \
                                divisa, devuelven un error 400 que lo indica.
                                - Los errores se devuelven en formato `application/problem+json` (RFC 9457). \
                                Los errores de validacion incluyen la propiedad `errors` con el mensaje de cada campo."""))
                .tags(List.of(
                        new Tag().name(TAG_AUTH).description("Login: devuelve el JWT que exigen el resto de endpoints"),
                        new Tag().name(TAG_ACCOUNTS).description("Cuentas bancarias, remuneradas, depositos, de inversion, efectivo, prestamos, tarjetas... y su historico de saldos"),
                        new Tag().name(TAG_CATEGORIES).description("Categorias para clasificar ingresos y gastos"),
                        new Tag().name(TAG_TRANSACTIONS).description("Ingresos y gastos"),
                        new Tag().name(TAG_RECURRING).description("Ingresos y gastos que se repiten y suscripciones a servicios"),
                        new Tag().name(TAG_TRANSFERS).description("Dinero que se mueve entre cuentas propias"),
                        new Tag().name(TAG_NET_WORTH).description("Cuentas, inversiones y criptomonedas menos deudas"),
                        new Tag().name(TAG_EXCHANGE_RATES).description("Valor de cada divisa en la moneda base"),
                        new Tag().name(TAG_BUDGETS).description("Limites de gasto mensuales por categoria"),
                        new Tag().name(TAG_SUMMARIES).description("Resumen de ingresos, gastos y ahorro de cada mes"),
                        new Tag().name(TAG_INVESTMENT_ASSETS).description("Acciones, ETF, fondos y bonos, y posiciones calculadas"),
                        new Tag().name(TAG_INVESTMENT_TRANSACTIONS).description("Compras, ventas, dividendos y splits"),
                        new Tag().name(TAG_CRYPTO_ASSETS).description("Criptomonedas seguidas y posiciones calculadas"),
                        new Tag().name(TAG_CRYPTO_TRANSACTIONS).description("Compras, ventas, transferencias y recompensas de criptomonedas"),
                        new Tag().name(TAG_SYNC).description("Saber si los datos han cambiado sin volver a descargarlos"),
                        new Tag().name(TAG_WALLET).description("Pagos con Apple Pay apuntados desde Atajos del iPhone"),
                        new Tag().name(TAG_GROUPS).description("Movimientos agrupados a mano (un viaje, una boda...) para saber cuanto suman"),
                        new Tag().name(TAG_PLANNING).description("Ingresos y gastos previstos (una compra, un viaje, suministros cada mes, una paga extra) que cuentan en la prevision del patrimonio")));
    }
}
