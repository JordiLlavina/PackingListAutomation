package com.puntotres.packinglist.propuestas.correo;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.puntotres.packinglist.propuestas.PropuestasProperties;
import com.puntotres.packinglist.propuestas.correo.Buzon.Carpeta;

/**
 * Las llamadas a Microsoft Graph, contra un servidor de mentira: que se pide
 * el token una vez, que el cuerpo se pide en texto, que el tamaño de un
 * adjunto se mira antes de bajarlo, y que mover y contestar se hacen como dice
 * la documentación. No prueba que Microsoft conteste así: eso solo lo dirá el
 * buzón de verdad.
 */
class BuzonGraphTest {

    /** La dirección del buzón y los ids van codificados en la ruta (@ es %40, = es %3D): Graph los acepta así. */
    private static final String BUZON = BuzonGraph.GRAPH + "/users/ia%40propuestas.test";

    private MockRestServiceServer microsoft;
    private BuzonGraph buzon;

    @BeforeEach
    void buzonConServidorDeMentira() {
        PropuestasProperties.Correo config = new PropuestasProperties.Correo();
        config.setTenantId("inquilino-1");
        config.setClientId("aplicacion-1");
        config.setClientSecret("secreto-1");
        config.setDireccion("ia@propuestas.test");
        RestClient.Builder builder = RestClient.builder();
        microsoft = MockRestServiceServer.bindTo(builder).build();
        buzon = new BuzonGraph(builder, config);
    }

    @Test
    void leeLaBandejaConElCuerpoEnTextoYSinBajarNingunAdjunto() {
        esperaElToken();
        microsoft.expect(requestTo(startsWith(BUZON + "/mailFolders/inbox/messages?$select=")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer token-1"))
                .andExpect(header("Prefer", "outlook.body-content-type=\"text\""))
                .andExpect(requestTo(containsString("uniqueBody")))
                .andRespond(withSuccess("""
                        {"value": [{
                          "id": "AAA=", "internetMessageId": "<uno@conceria.test>", "subject": "Fwd: scheda",
                          "from": {"emailAddress": {"name": "Marta", "address": "Marta@Propuestas.Test"}},
                          "receivedDateTime": "2026-11-27T09:31:00Z", "hasAttachments": true,
                          "body": {"contentType": "text", "content": "Piel\\n\\nDe: Luca\\nEnviado: hoy\\nscheda"},
                          "uniqueBody": {"contentType": "text", "content": "Piel"}
                        }]}""", MediaType.APPLICATION_JSON));

        List<CorreoRecibido> correos = buzon.pendientes();

        // Ninguna petición más que el token y la lista: los adjuntos se piden aparte, cuando el remitente ya ha pasado.
        microsoft.verify();
        assertEquals(1, correos.size());
        CorreoRecibido correo = correos.get(0);
        assertEquals("AAA=", correo.id());
        assertEquals("<uno@conceria.test>", correo.idMensaje());
        assertEquals("Marta@Propuestas.Test", correo.deCorreo());
        assertEquals("Fwd: scheda", correo.asunto());
        assertTrue(correo.cuerpo().startsWith("Piel\n\nDe: Luca"));
        assertEquals("Piel", correo.cuerpoPropio());
    }

    @Test
    void losAdjuntosSePidenAparteYSoloSeBajanLosQueCaben() {
        esperaElToken();
        microsoft.expect(requestTo(startsWith(BUZON + "/messages/AAA%3D/attachments?$select=")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"value": [
                          {"@odata.type": "#microsoft.graph.fileAttachment", "id": "adj-1", "name": "scheda.pdf",
                           "contentType": "application/pdf", "size": 1200, "isInline": false},
                          {"@odata.type": "#microsoft.graph.fileAttachment", "id": "adj-2", "name": "logo.png",
                           "contentType": "image/png", "size": 4000, "isInline": true},
                          {"@odata.type": "#microsoft.graph.fileAttachment", "id": "adj-3", "name": "catalogo.pdf",
                           "contentType": "application/pdf", "size": 30000000, "isInline": false},
                          {"@odata.type": "#microsoft.graph.itemAttachment", "id": "adj-4", "name": "otro correo",
                           "size": 900, "isInline": false},
                          {"@odata.type": "#microsoft.graph.fileAttachment", "id": "adj-5", "name": "foto.jpg",
                           "contentType": "image/jpeg", "size": 400000, "isInline": true}
                        ]}""", MediaType.APPLICATION_JSON));
        microsoft.expect(requestTo(BUZON + "/messages/AAA%3D/attachments/adj-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(contenido("%PDF-de-prueba"), MediaType.APPLICATION_JSON));
        microsoft.expect(requestTo(BUZON + "/messages/AAA%3D/attachments/adj-5"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(contenido("foto-de-prueba"), MediaType.APPLICATION_JSON));

        AdjuntosCorreo ficheros = buzon.adjuntos("AAA=");

        microsoft.verify();
        assertEquals(List.of("scheda.pdf", "foto.jpg"), ficheros.adjuntos().stream().map(a -> a.nombre()).toList(),
                "ni el icono de la firma, ni el que no cabe, ni un correo adjunto; la foto pegada en el cuerpo, sí");
        assertArrayEquals("%PDF-de-prueba".getBytes(StandardCharsets.UTF_8), ficheros.adjuntos().get(0).bytes());
        assertEquals(List.of("catalogo.pdf"), ficheros.demasiadoGrandes(),
                "el que pasa de 25 MB no se baja: se mira su tamaño antes");
    }

    @Test
    void mueveBuscandoLaCarpetaYCreandolaSiNoExisteYLaRecuerda() {
        esperaElToken();
        microsoft.expect(requestTo(startsWith(BUZON + "/mailFolders?$filter=")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(requestTo(containsString("Procesados")))
                .andRespond(withSuccess("{\"value\": []}", MediaType.APPLICATION_JSON));
        microsoft.expect(requestTo(BUZON + "/mailFolders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.displayName").value("Procesados"))
                .andRespond(withSuccess("{\"id\": \"carpeta-1\", \"displayName\": \"Procesados\"}",
                        MediaType.APPLICATION_JSON));
        microsoft.expect(requestTo(BUZON + "/messages/AAA%3D/move"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.destinationId").value("carpeta-1"))
                .andRespond(withSuccess("{\"id\": \"BBB=\"}", MediaType.APPLICATION_JSON));
        microsoft.expect(requestTo(BUZON + "/messages/CCC%3D/move"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer token-1"))
                .andExpect(jsonPath("$.destinationId").value("carpeta-1"))
                .andRespond(withSuccess("{\"id\": \"DDD=\"}", MediaType.APPLICATION_JSON));

        buzon.mover("AAA=", Carpeta.PROCESADOS);
        buzon.mover("CCC=", Carpeta.PROCESADOS);

        microsoft.verify();
    }

    @Test
    void contestaEnTextoALaDireccionQueSeLeDa() {
        esperaElToken();
        microsoft.expect(requestTo(BUZON + "/sendMail"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.message.subject").value("Re: Fwd: scheda"))
                .andExpect(jsonPath("$.message.body.contentType").value("Text"))
                .andExpect(jsonPath("$.message.body.content").value("He recibido tu correo."))
                .andExpect(jsonPath("$.message.toRecipients.length()").value(1))
                .andExpect(jsonPath("$.message.toRecipients[0].emailAddress.address").value("marta@propuestas.test"))
                .andRespond(withStatus(HttpStatus.ACCEPTED));

        buzon.enviar("marta@propuestas.test", "Re: Fwd: scheda", "He recibido tu correo.");

        microsoft.verify();
    }

    @Test
    void unSecretoCaducadoSeDiceConPalabras() {
        microsoft.expect(requestTo(BuzonGraph.LOGIN + "/inquilino-1/oauth2/v2.0/token"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": \"invalid_client\"}"));

        BuzonFallido fallo = assertThrows(BuzonFallido.class, () -> buzon.pendientes());

        assertTrue(fallo.getMessage().contains("identificarse en Microsoft") && fallo.getMessage().contains("401")
                && fallo.getMessage().contains("caducado el secreto"), fallo.getMessage());
    }

    @Test
    void unaPeticionQueMicrosoftNoEntiendeNoMandaAMirarElSecreto() {
        esperaElToken();
        microsoft.expect(requestTo(startsWith(BUZON + "/mailFolders/inbox/messages?$select=")))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": \"BadRequest\"}}"));

        BuzonFallido fallo = assertThrows(BuzonFallido.class, () -> buzon.pendientes());

        assertTrue(fallo.getMessage().contains("400") && !fallo.getMessage().contains("secreto del buzón"),
                fallo.getMessage());
    }

    @Test
    void unTokenQueMicrosoftYaNoAceptaSiApuntaAlSecreto() {
        esperaElToken();
        microsoft.expect(requestTo(startsWith(BUZON + "/mailFolders/inbox/messages?$select=")))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": \"InvalidAuthenticationToken\"}}"));

        BuzonFallido fallo = assertThrows(BuzonFallido.class, () -> buzon.pendientes());

        assertTrue(fallo.getMessage().contains("401") && fallo.getMessage().contains("caducado el secreto"),
                fallo.getMessage());
    }

    @Test
    void sinSusCuatroValoresNoHayBuzon() {
        assertTrue(buzon.disponible());
        PropuestasProperties.Correo aMedias = new PropuestasProperties.Correo();
        aMedias.setTenantId("inquilino-1");
        aMedias.setDireccion("ia@propuestas.test");
        assertFalse(new BuzonGraph(RestClient.builder(), aMedias).disponible());

        PropuestasProperties.Correo apagado = new PropuestasProperties.Correo();
        apagado.setTenantId("t");
        apagado.setClientId("c");
        apagado.setClientSecret("s");
        apagado.setDireccion("ia@propuestas.test");
        apagado.setActivo(false);
        assertFalse(apagado.configurado(), "con el canal apagado no se habla con el buzón aunque estén las claves");
    }

    private void esperaElToken() {
        microsoft.expect(requestTo(BuzonGraph.LOGIN + "/inquilino-1/oauth2/v2.0/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("grant_type=client_credentials")))
                .andExpect(content().string(containsString("client_id=aplicacion-1")))
                .andExpect(content().string(containsString("scope=https%3A%2F%2Fgraph.microsoft.com%2F.default")))
                .andRespond(withSuccess("{\"access_token\": \"token-1\", \"expires_in\": 3600}",
                        MediaType.APPLICATION_JSON));
    }
    /** El cuerpo con que Graph devuelve un adjunto de fichero: su contenido en base64. */
    private static String contenido(String texto) {
        return "{\"@odata.type\": \"#microsoft.graph.fileAttachment\", \"contentBytes\": \""
                + Base64.getEncoder().encodeToString(texto.getBytes(StandardCharsets.UTF_8)) + "\"}";
    }
}
