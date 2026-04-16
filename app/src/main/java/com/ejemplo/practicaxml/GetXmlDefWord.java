package com.ejemplo.practicaxml;

import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GetXmlDefWord {
    private static final String TAG = "GetXmlDefWord";
    // API RAE - Diccionario de la Real Academia Española (PRINCIPAL para español)
    private static final String RAE_URL = "https://api.rae-api.com/api/v1/search?word=";
    // DictionaryAPI - Soporte para español e inglés
    private static final String DICTIONARY_API_ES_URL = "https://api.dictionaryapi.dev/api/v2/entries/es/";
    private static final String DICTIONARY_API_EN_URL = "https://api.dictionaryapi.dev/api/v2/entries/en/";
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    
    public interface XmlResponseCallback {
        void onSuccess(String xmlResponse);
        void onError(String errorMessage);
    }
    
    public static void fetchDefinition(String word, XmlResponseCallback callback) {
        executor.execute(() -> {
            String searchWord = (word == null || word.trim().isEmpty()) ? "casa" : word.trim();
            
            try {
                // Limpiar y preparar la palabra
                searchWord = searchWord.trim();
                
                // Si hay espacios, tomar solo la primera palabra
                if (searchWord.contains(" ")) {
                    searchWord = searchWord.split("\\s+")[0];
                }
                
                // Detectar idioma (español o inglés)
                boolean isSpanish = detectLanguage(searchWord);
                
                // Codificar la palabra para URL
                String encodedWord = java.net.URLEncoder.encode(searchWord, "UTF-8");
                
                // Si después de limpiar está vacía, usar palabra por defecto
                if (searchWord.isEmpty()) {
                    searchWord = "casa";
                    encodedWord = "casa";
                    isSpanish = true;
                    Log.w(TAG, "Palabra inválida, usando 'casa' por defecto");
                }
                
                // Intentar primero con RAE si es español
                if (isSpanish) {
                    Log.d(TAG, "Palabra detectada como español, buscando en RAE...");
                    tryRAEAPI(searchWord, encodedWord, callback);
                } else {
                    // Si es inglés, usar DictionaryAPI directamente
                    Log.d(TAG, "Palabra detectada como inglés, buscando en DictionaryAPI...");
                    tryDictionaryAPI(searchWord, encodedWord, "en", callback);
                }
        } catch (IOException e) {
                String errorMsg = "Error en la red: " + e.getMessage();
                Log.e(TAG, errorMsg);
                callback.onError(errorMsg);
            } catch (Exception e) {
                String errorMsg = "Error inesperado: " + e.getMessage();
                Log.e(TAG, errorMsg, e);
                callback.onError(errorMsg);
            }
        });
    }
    
    private static class ResponseResult {
        int responseCode;
        String response;
        
        ResponseResult(int code, String resp) {
            responseCode = code;
            response = resp;
        }
    }

    private static ResponseResult getResponse(URL url) throws IOException {
        HttpURLConnection urlConnection = (HttpURLConnection) url.openConnection();
        urlConnection.setConnectTimeout(10000); // 10 segundos
        urlConnection.setReadTimeout(10000); // 10 segundos
        urlConnection.setRequestMethod("GET");
        urlConnection.setRequestProperty("Accept", "application/json");
        
        try {
            int responseCode = urlConnection.getResponseCode();
            InputStream in;
            
            if (responseCode == HttpURLConnection.HTTP_OK) {
                in = urlConnection.getInputStream();
            } else {
                // Leer el mensaje de error del servidor
                in = urlConnection.getErrorStream();
                if (in == null) {
                    return new ResponseResult(responseCode, null);
                }
            }
            
            Scanner scanner = new Scanner(in);
            scanner.useDelimiter("\\A");
            boolean hasInput = scanner.hasNext();
            String response = null;
            
            if (hasInput) {
                response = scanner.next();
            }
            
            scanner.close();
            in.close();
            
            return new ResponseResult(responseCode, response);
        } finally {
            urlConnection.disconnect();
        }
    }
    
    // Detectar si la palabra es en español o inglés
    private static boolean detectLanguage(String word) {
        String lowerWord = word.toLowerCase();
        
        // Caracteres típicos del español
        if (lowerWord.matches(".*[áéíóúñü].*")) {
            return true; // Español
        }
        
        // Patrones comunes en inglés
        if (lowerWord.matches(".*(th|sh|ch|ck|ing|tion|sion).*")) {
            // Pero verificar que no sea español con estos patrones
            if (!lowerWord.matches(".*[áéíóúñü].*")) {
                return false; // Probablemente inglés
            }
        }
        
        // Por defecto, asumir español si no hay indicadores claros
        return true;
    }
    
    private static void tryRAEAPI(String searchWord, String encodedWord, XmlResponseCallback callback) {
        try {
            String raeUrl = RAE_URL + encodedWord;
            URL raeUrlWord = new URL(raeUrl);
            
            Log.d(TAG, "Buscando en RAE API: " + raeUrl);
            ResponseResult raeResult = getResponse(raeUrlWord);
            
            if (raeResult.responseCode == HttpURLConnection.HTTP_OK) {
                if (raeResult.response != null && !raeResult.response.isEmpty()) {
                    if (raeResult.response.trim().startsWith("{") || raeResult.response.trim().startsWith("[")) {
                        callback.onSuccess(raeResult.response);
                        return;
                    }
                }
            }
            
            // Si falla RAE, intentar con DictionaryAPI en español
            Log.d(TAG, "No encontrado en RAE, intentando con DictionaryAPI (español)...");
            tryDictionaryAPI(searchWord, encodedWord, "es", callback);
        } catch (Exception e) {
            Log.e(TAG, "Error en RAE: " + e.getMessage());
            tryDictionaryAPI(searchWord, encodedWord, "es", callback);
        }
    }
    
    private static void tryDictionaryAPI(String searchWord, String encodedWord, String language, XmlResponseCallback callback) {
        try {
            String dictUrl = (language.equals("en")) ? DICTIONARY_API_EN_URL : DICTIONARY_API_ES_URL;
            dictUrl += encodedWord;
            URL dictUrlWord = new URL(dictUrl);
            
            Log.d(TAG, "Buscando en DictionaryAPI (" + language + "): " + dictUrl);
            ResponseResult dictResult = getResponse(dictUrlWord);
            
            if (dictResult.responseCode == HttpURLConnection.HTTP_OK) {
                if (dictResult.response != null && !dictResult.response.isEmpty()) {
                    callback.onSuccess(dictResult.response);
                    return;
                }
            }
            
            // Último recurso: diccionario local (solo español)
            if (language.equals("es")) {
                String localDefinition = getLocalDefinition(searchWord);
                if (localDefinition != null) {
                    callback.onSuccess(localDefinition);
                    return;
                }
            }
            
            callback.onError("Palabra no encontrada en el diccionario.");
        } catch (Exception e) {
            Log.e(TAG, "Error en DictionaryAPI: " + e.getMessage());
            // Último recurso: diccionario local (solo español)
            if (language.equals("es")) {
                String localDefinition = getLocalDefinition(searchWord);
                if (localDefinition != null) {
                    callback.onSuccess(localDefinition);
                    return;
                }
            }
            callback.onError("No se pudo obtener la definición. Verifica tu conexión a internet.");
        }
    }
    
    public static void shutdown() {
        executor.shutdown();
    }
    
    // Diccionario local completo para palabras comunes en español
    private static String getLocalDefinition(String word) {
        String lowerWord = word.toLowerCase().trim();
        
        // Normalizar variantes (sin acentos, etc.)
        String normalized = normalizeWord(lowerWord);
        
        // Diccionario completo de palabras comunes en español
        // Sustantivos - Hogar y objetos
        if (matches(normalized, "casa", "casas")) 
            return createLocalJSON("casa", "Edificio para habitar. Lugar donde vive una persona o familia.");
        if (matches(normalized, "libro", "libros")) 
            return createLocalJSON("libro", "Conjunto de hojas de papel encuadernadas que forman un volumen con texto o imágenes.");
        if (matches(normalized, "mesa", "mesas")) 
            return createLocalJSON("mesa", "Mueble compuesto de una tabla horizontal sostenida por una o varias patas.");
        if (matches(normalized, "silla", "sillas")) 
            return createLocalJSON("silla", "Asiento con respaldo, generalmente para una persona.");
        if (matches(normalized, "cama", "camas")) 
            return createLocalJSON("cama", "Mueble para dormir o descansar, formado por un armazón y un colchón.");
        if (matches(normalized, "ventana", "ventanas")) 
            return createLocalJSON("ventana", "Abertura en la pared de un edificio para dar luz y ventilación.");
        if (matches(normalized, "puerta", "puertas")) 
            return createLocalJSON("puerta", "Abertura en la pared para entrar y salir de un lugar.");
        if (matches(normalized, "cocina", "cocinas")) 
            return createLocalJSON("cocina", "Lugar de la casa donde se prepara la comida. Aparato para cocinar.");
        if (matches(normalized, "baño", "bano", "baños", "banos")) 
            return createLocalJSON("baño", "Habitación de la casa con sanitarios y ducha o bañera.");
        if (matches(normalized, "sala", "salas")) 
            return createLocalJSON("sala", "Habitación principal de una casa donde se recibe a las visitas.");
        
        // Tecnología
        if (matches(normalized, "computadora", "computadoras", "ordenador", "ordenadores")) 
            return createLocalJSON("computadora", "Máquina electrónica que procesa y almacena información, capaz de realizar cálculos y ejecutar programas.");
        if (matches(normalized, "telefono", "teléfono", "telefonos", "teléfonos")) 
            return createLocalJSON("teléfono", "Aparato que transmite sonidos a distancia mediante señales eléctricas.");
        if (matches(normalized, "celular", "celulares", "movil", "móvil", "mobiles", "móviles")) 
            return createLocalJSON("celular", "Teléfono portátil sin cables que funciona mediante ondas de radio.");
        if (matches(normalized, "televisor", "televisores", "television", "televisión", "tv")) 
            return createLocalJSON("televisor", "Aparato que recibe y reproduce imágenes y sonidos transmitidos a distancia.");
        if (matches(normalized, "internet")) 
            return createLocalJSON("internet", "Red mundial de computadoras interconectadas que permite compartir información.");
        if (matches(normalized, "tablet", "tableta", "tablets", "tabletas")) 
            return createLocalJSON("tablet", "Dispositivo electrónico portátil con pantalla táctil, más grande que un celular.");
        
        // Naturaleza
        if (matches(normalized, "agua", "aguas")) 
            return createLocalJSON("agua", "Líquido incoloro, inodoro e insípido, esencial para la vida.");
        if (matches(normalized, "sol", "soles")) 
            return createLocalJSON("sol", "Estrella alrededor de la cual gira la Tierra y que proporciona luz y calor.");
        if (matches(normalized, "luna", "lunas")) 
            return createLocalJSON("luna", "Satélite natural de la Tierra, visible por la noche.");
        if (matches(normalized, "arbol", "árbol", "arboles", "árboles")) 
            return createLocalJSON("árbol", "Planta de tronco leñoso que se ramifica a cierta altura del suelo.");
        if (matches(normalized, "flor", "flores")) 
            return createLocalJSON("flor", "Órgano reproductor de las plantas angiospermas, generalmente de colores vistosos.");
        if (matches(normalized, "pajaro", "pájaro", "pajaros", "pájaros")) 
            return createLocalJSON("pájaro", "Animal vertebrado de sangre caliente, con pico, alas y plumas.");
        if (matches(normalized, "mar", "mares")) 
            return createLocalJSON("mar", "Masa de agua salada que cubre la mayor parte de la superficie terrestre.");
        if (matches(normalized, "rio", "río", "rios", "ríos")) 
            return createLocalJSON("río", "Corriente continua de agua que desemboca en el mar, un lago u otro río.");
        if (matches(normalized, "montaña", "montañas", "montana", "montanas")) 
            return createLocalJSON("montaña", "Elevación natural del terreno de gran altura.");
        if (matches(normalized, "cielo", "cielos")) 
            return createLocalJSON("cielo", "Espacio que se ve sobre la Tierra, de color azul durante el día.");
        
        // Animales
        if (matches(normalized, "perro", "perros")) 
            return createLocalJSON("perro", "Mamífero doméstico de la familia de los cánidos, usado como animal de compañía.");
        if (matches(normalized, "gato", "gatos")) 
            return createLocalJSON("gato", "Mamífero carnívoro doméstico de la familia de los félidos.");
        if (matches(normalized, "caballo", "caballos")) 
            return createLocalJSON("caballo", "Mamífero cuadrúpedo doméstico, usado como animal de carga y montura.");
        if (matches(normalized, "vaca", "vacas")) 
            return createLocalJSON("vaca", "Mamífero rumiante doméstico, hembra del toro, que da leche.");
        if (matches(normalized, "pato", "patos")) 
            return createLocalJSON("pato", "Ave acuática de pico ancho y patas palmeadas.");
        if (matches(normalized, "pez", "peces")) 
            return createLocalJSON("pez", "Animal vertebrado acuático con branquias y aletas.");
        if (matches(normalized, "leon", "león", "leones", "leones")) 
            return createLocalJSON("león", "Mamífero carnívoro de gran tamaño, de la familia de los félidos.");
        if (matches(normalized, "tigre", "tigres")) 
            return createLocalJSON("tigre", "Mamífero carnívoro de gran tamaño, de pelaje rayado.");
        if (matches(normalized, "oso", "osos")) 
            return createLocalJSON("oso", "Mamífero plantígrado de gran tamaño, omnívoro.");
        if (matches(normalized, "elefante", "elefantes")) 
            return createLocalJSON("elefante", "Mamífero de gran tamaño con trompa y colmillos.");
        
        // Transporte
        if (matches(normalized, "coche", "coches", "carro", "carros", "auto", "autos", "automovil", "automóvil")) 
            return createLocalJSON("coche", "Vehículo automóvil de cuatro ruedas para transporte de personas.");
        if (matches(normalized, "bicicleta", "bicicletas", "bici", "bicis")) 
            return createLocalJSON("bicicleta", "Vehículo de dos ruedas que se impulsa con los pies mediante pedales.");
        if (matches(normalized, "avion", "avión", "aviones", "aviones")) 
            return createLocalJSON("avión", "Aeronave más pesada que el aire, con alas y motores.");
        if (matches(normalized, "barco", "barcos")) 
            return createLocalJSON("barco", "Embarcación de gran tamaño para navegar por el mar.");
        if (matches(normalized, "tren", "trenes")) 
            return createLocalJSON("tren", "Conjunto de vagones arrastrados por una locomotora sobre raíles.");
        if (matches(normalized, "bus", "buses", "autobus", "autobús", "autobuses", "autobuses")) 
            return createLocalJSON("autobús", "Vehículo de transporte público para muchas personas.");
        
        // Educación
        if (matches(normalized, "escuela", "escuelas")) 
            return createLocalJSON("escuela", "Establecimiento donde se imparte enseñanza.");
        if (matches(normalized, "colegio", "colegios")) 
            return createLocalJSON("colegio", "Centro de enseñanza, especialmente de educación primaria o secundaria.");
        if (matches(normalized, "universidad", "universidades")) 
            return createLocalJSON("universidad", "Institución de enseñanza superior que otorga títulos académicos.");
        if (matches(normalized, "maestro", "maestros", "profesor", "profesores", "profesora", "profesoras")) 
            return createLocalJSON("maestro", "Persona que enseña una ciencia, arte u oficio.");
        if (matches(normalized, "estudiante", "estudiantes", "alumno", "alumnos", "alumna", "alumnas")) 
            return createLocalJSON("estudiante", "Persona que cursa estudios en un centro de enseñanza.");
        if (matches(normalized, "clase", "clases")) 
            return createLocalJSON("clase", "Grupo de alumnos que reciben enseñanza juntos. Lección o asignatura.");
        if (matches(normalized, "examen", "examenes", "exámenes")) 
            return createLocalJSON("examen", "Prueba para evaluar los conocimientos de un estudiante.");
        if (matches(normalized, "tarea", "tareas", "deberes")) 
            return createLocalJSON("tarea", "Trabajo que se debe realizar, especialmente el escolar.");
        
        // Personas y relaciones
        if (matches(normalized, "amigo", "amigos", "amiga", "amigas")) 
            return createLocalJSON("amigo", "Persona que tiene amistad con otra.");
        if (matches(normalized, "familia", "familias")) 
            return createLocalJSON("familia", "Grupo de personas emparentadas entre sí que viven juntas.");
        if (matches(normalized, "padre", "padres", "papa", "papá", "papas", "papás")) 
            return createLocalJSON("padre", "Varón que ha engendrado uno o más hijos. Hombre respecto de sus hijos.");
        if (matches(normalized, "madre", "madres", "mama", "mamá", "mamas", "mamás")) 
            return createLocalJSON("madre", "Mujer que ha parido uno o más hijos. Mujer respecto de sus hijos.");
        if (matches(normalized, "hijo", "hijos", "hija", "hijas")) 
            return createLocalJSON("hijo", "Persona respecto de sus padres. Descendiente directo.");
        if (matches(normalized, "hermano", "hermanos", "hermana", "hermanas")) 
            return createLocalJSON("hermano", "Persona respecto de otra que tiene los mismos padres.");
        if (matches(normalized, "abuelo", "abuelos", "abuela", "abuelas")) 
            return createLocalJSON("abuelo", "Padre o madre del padre o de la madre de una persona.");
        if (matches(normalized, "nino", "niño", "ninos", "niños", "nina", "niña", "ninas", "niñas")) 
            return createLocalJSON("niño", "Persona que está en la infancia.");
        if (matches(normalized, "hombre", "hombres")) 
            return createLocalJSON("hombre", "Ser humano de sexo masculino.");
        if (matches(normalized, "mujer", "mujeres")) 
            return createLocalJSON("mujer", "Ser humano de sexo femenino.");
        if (matches(normalized, "persona", "personas")) 
            return createLocalJSON("persona", "Individuo de la especie humana.");
        
        // Trabajo y economía
        if (matches(normalized, "trabajo", "trabajos")) 
            return createLocalJSON("trabajo", "Actividad física o intelectual que se realiza para obtener un beneficio.");
        if (matches(normalized, "dinero", "dineros")) 
            return createLocalJSON("dinero", "Medio de cambio de valor convencional aceptado universalmente.");
        if (matches(normalized, "oficina", "oficinas")) 
            return createLocalJSON("oficina", "Lugar donde se realiza trabajo administrativo o profesional.");
        if (matches(normalized, "empresa", "empresas")) 
            return createLocalJSON("empresa", "Organización dedicada a actividades comerciales o industriales.");
        if (matches(normalized, "negocio", "negocios")) 
            return createLocalJSON("negocio", "Actividad comercial o transacción con fines de lucro.");
        if (matches(normalized, "tienda", "tiendas", "tienda", "tiendas")) 
            return createLocalJSON("tienda", "Establecimiento donde se venden productos al público.");
        if (matches(normalized, "supermercado", "supermercados")) 
            return createLocalJSON("supermercado", "Tienda de gran tamaño donde se venden productos de alimentación y otros.");
        
        // Comida
        if (matches(normalized, "comida", "comidas", "alimento", "alimentos")) 
            return createLocalJSON("comida", "Sustancia que se ingiere para nutrirse. Alimento.");
        if (matches(normalized, "pan", "panes")) 
            return createLocalJSON("pan", "Alimento hecho con harina, agua y levadura, cocido al horno.");
        if (matches(normalized, "leche", "leches")) 
            return createLocalJSON("leche", "Líquido blanco que producen las hembras de los mamíferos para alimentar a sus crías.");
        if (matches(normalized, "huevo", "huevos")) 
            return createLocalJSON("huevo", "Célula reproductora de las aves, especialmente la de gallina, usada como alimento.");
        if (matches(normalized, "carne", "carnes")) 
            return createLocalJSON("carne", "Parte muscular del cuerpo de los animales, usada como alimento.");
        if (matches(normalized, "pescado", "pescados")) 
            return createLocalJSON("pescado", "Pez comestible capturado para consumo humano.");
        if (matches(normalized, "fruta", "frutas")) 
            return createLocalJSON("fruta", "Fruto comestible de ciertas plantas, generalmente dulce.");
        if (matches(normalized, "verdura", "verduras", "vegetal", "vegetales")) 
            return createLocalJSON("verdura", "Hortaliza, especialmente la de hoja verde.");
        if (matches(normalized, "arroz", "arroces")) 
            return createLocalJSON("arroz", "Planta gramínea cuyo grano se usa como alimento básico.");
        if (matches(normalized, "pasta", "pastas")) 
            return createLocalJSON("pasta", "Alimento hecho con harina y agua, como espaguetis, macarrones, etc.");
        if (matches(normalized, "pizza", "pizzas")) 
            return createLocalJSON("pizza", "Plato italiano consistente en una base de masa cubierta con ingredientes.");
        if (matches(normalized, "cafe", "café", "cafes", "cafés")) 
            return createLocalJSON("café", "Bebida que se obtiene de los granos tostados y molidos del cafeto.");
        if (matches(normalized, "agua", "aguas")) 
            return createLocalJSON("agua", "Líquido incoloro, inodoro e insípido, esencial para la vida.");
        
        // Ropa
        if (matches(normalized, "camisa", "camisas")) 
            return createLocalJSON("camisa", "Prenda de vestir que cubre el torso, con cuello y mangas.");
        if (matches(normalized, "pantalon", "pantalón", "pantalones")) 
            return createLocalJSON("pantalón", "Prenda de vestir que cubre desde la cintura hasta los pies.");
        if (matches(normalized, "zapato", "zapatos")) 
            return createLocalJSON("zapato", "Calzado que cubre el pie hasta el tobillo.");
        if (matches(normalized, "vestido", "vestidos")) 
            return createLocalJSON("vestido", "Prenda de una sola pieza que cubre el cuerpo de la mujer.");
        if (matches(normalized, "sombrero", "sombreros")) 
            return createLocalJSON("sombrero", "Prenda que se usa en la cabeza para protegerse del sol.");
        
        // Deportes
        if (matches(normalized, "futbol", "fútbol", "futboles", "fútboles")) 
            return createLocalJSON("fútbol", "Deporte que se juega entre dos equipos de once jugadores con un balón.");
        if (matches(normalized, "balon", "balón", "balones", "balones", "pelota", "pelotas")) 
            return createLocalJSON("balón", "Objeto esférico usado en diversos deportes.");
        if (matches(normalized, "juego", "juegos")) 
            return createLocalJSON("juego", "Actividad recreativa o deportiva con reglas.");
        if (matches(normalized, "deporte", "deportes")) 
            return createLocalJSON("deporte", "Actividad física que se practica siguiendo ciertas reglas.");
        
        // Tiempo y colores
        if (matches(normalized, "tiempo", "tiempos")) 
            return createLocalJSON("tiempo", "Duración de las cosas sujetas a cambio. Estado atmosférico.");
        if (matches(normalized, "dia", "día", "dias", "días")) 
            return createLocalJSON("día", "Período de 24 horas. Tiempo durante el cual hay luz solar.");
        if (matches(normalized, "noche", "noches")) 
            return createLocalJSON("noche", "Tiempo durante el cual no hay luz solar.");
        if (matches(normalized, "semana", "semanas")) 
            return createLocalJSON("semana", "Período de siete días consecutivos.");
        if (matches(normalized, "mes", "meses")) 
            return createLocalJSON("mes", "Cada uno de los doce períodos en que se divide el año.");
        if (matches(normalized, "ano", "año", "anos", "años")) 
            return createLocalJSON("año", "Período de doce meses. Tiempo que tarda la Tierra en dar una vuelta al Sol.");
        if (matches(normalized, "hora", "horas")) 
            return createLocalJSON("hora", "Unidad de tiempo equivalente a 60 minutos.");
        if (matches(normalized, "minuto", "minutos")) 
            return createLocalJSON("minuto", "Unidad de tiempo equivalente a 60 segundos.");
        if (matches(normalized, "rojo", "rojos", "roja", "rojas")) 
            return createLocalJSON("rojo", "Color primario, como el de la sangre o el fuego.");
        if (matches(normalized, "azul", "azules")) 
            return createLocalJSON("azul", "Color primario, como el del cielo sin nubes.");
        if (matches(normalized, "verde", "verdes")) 
            return createLocalJSON("verde", "Color secundario, como el de la hierba.");
        if (matches(normalized, "amarillo", "amarillos", "amarilla", "amarillas")) 
            return createLocalJSON("amarillo", "Color primario, como el del sol o el limón.");
        if (matches(normalized, "blanco", "blancos", "blanca", "blancas")) 
            return createLocalJSON("blanco", "Color que resulta de la mezcla de todos los colores de la luz.");
        if (matches(normalized, "negro", "negros", "negra", "negras")) 
            return createLocalJSON("negro", "Color que resulta de la ausencia de luz.");
        
        // Verbos comunes (en infinitivo)
        if (matches(normalized, "ser", "eres", "es", "somos", "sois", "son")) 
            return createLocalJSON("ser", "Verbo copulativo. Existir, tener lugar.");
        if (matches(normalized, "estar", "estas", "esta", "estamos", "estais", "estan", "están")) 
            return createLocalJSON("estar", "Hallarse, encontrarse en un lugar o situación.");
        if (matches(normalized, "tener", "tienes", "tiene", "tenemos", "teneis", "tienen")) 
            return createLocalJSON("tener", "Poseer algo. Estar en posesión de.");
        if (matches(normalized, "hacer", "haces", "hace", "hacemos", "haceis", "hacen")) 
            return createLocalJSON("hacer", "Realizar, ejecutar una acción. Producir, crear.");
        if (matches(normalized, "decir", "dices", "dice", "decimos", "decis", "dicen")) 
            return createLocalJSON("decir", "Expresar algo con palabras. Manifestar, comunicar.");
        if (matches(normalized, "ir", "vas", "va", "vamos", "vais", "van")) 
            return createLocalJSON("ir", "Moverse hacia un lugar. Dirigirse a algún sitio.");
        if (matches(normalized, "ver", "ves", "ve", "vemos", "veis", "ven")) 
            return createLocalJSON("ver", "Percibir con los ojos. Observar, contemplar.");
        if (matches(normalized, "saber", "sabes", "sabe", "sabemos", "sabeis", "saben")) 
            return createLocalJSON("saber", "Tener conocimiento o noticia de algo. Conocer.");
        if (matches(normalized, "querer", "quieres", "quiere", "queremos", "quereis", "quieren")) 
            return createLocalJSON("querer", "Desear algo. Amar, tener afecto.");
        if (matches(normalized, "poder", "puedes", "puede", "podemos", "podeis", "pueden")) 
            return createLocalJSON("poder", "Tener capacidad o facultad para hacer algo.");
        if (matches(normalized, "hablar", "hablas", "habla", "hablamos", "hablais", "hablan")) 
            return createLocalJSON("hablar", "Expresarse con palabras. Comunicarse verbalmente.");
        if (matches(normalized, "comer", "comes", "come", "comemos", "comeis", "comen")) 
            return createLocalJSON("comer", "Ingerir alimentos. Tomar comida.");
        if (matches(normalized, "beber", "bebes", "bebe", "bebemos", "bebeis", "beben")) 
            return createLocalJSON("beber", "Ingerir líquidos. Tomar bebidas.");
        if (matches(normalized, "dormir", "duermes", "duerme", "dormimos", "dormis", "duermen")) 
            return createLocalJSON("dormir", "Descansar en estado de sueño. Reposar.");
        if (matches(normalized, "caminar", "caminas", "camina", "caminamos", "caminais", "caminan")) 
            return createLocalJSON("caminar", "Andar, desplazarse a pie.");
        if (matches(normalized, "correr", "corres", "corre", "corremos", "correis", "corren")) 
            return createLocalJSON("correr", "Desplazarse rápidamente a pie. Moverse con velocidad.");
        if (matches(normalized, "leer", "lees", "lee", "leemos", "leeis", "leen")) 
            return createLocalJSON("leer", "Interpretar y comprender lo escrito. Pasar la vista por un texto.");
        if (matches(normalized, "escribir", "escribes", "escribe", "escribimos", "escribis", "escriben")) 
            return createLocalJSON("escribir", "Representar palabras o ideas con letras o signos.");
        if (matches(normalized, "estudiar", "estudias", "estudia", "estudiamos", "estudiais", "estudian")) 
            return createLocalJSON("estudiar", "Aplicar la inteligencia para aprender o comprender algo.");
        if (matches(normalized, "trabajar", "trabajas", "trabaja", "trabajamos", "trabajais", "trabajan")) 
            return createLocalJSON("trabajar", "Realizar una actividad para obtener un beneficio.");
        
        // Adjetivos comunes
        if (matches(normalized, "grande", "grandes")) 
            return createLocalJSON("grande", "De tamaño superior al normal. Importante, notable.");
        if (matches(normalized, "pequeno", "pequeño", "pequenos", "pequeños", "pequena", "pequeña", "pequenas", "pequeñas")) 
            return createLocalJSON("pequeño", "De tamaño inferior al normal. De poca importancia.");
        if (matches(normalized, "bueno", "buenos", "buena", "buenas")) 
            return createLocalJSON("bueno", "De calidad positiva. Que tiene cualidades favorables.");
        if (matches(normalized, "malo", "malos", "mala", "malas")) 
            return createLocalJSON("malo", "De calidad negativa. Que tiene defectos o carencias.");
        if (matches(normalized, "bonito", "bonitos", "bonita", "bonitas")) 
            return createLocalJSON("bonito", "Agradable a la vista. Hermoso, lindo.");
        if (matches(normalized, "feo", "feos", "fea", "feas")) 
            return createLocalJSON("feo", "Desagradable a la vista. Que carece de belleza.");
        if (matches(normalized, "nuevo", "nuevos", "nueva", "nuevas")) 
            return createLocalJSON("nuevo", "Recién hecho o adquirido. Reciente, moderno.");
        if (matches(normalized, "viejo", "viejos", "vieja", "viejas")) 
            return createLocalJSON("viejo", "De mucha edad. Antiguo, usado.");
        if (matches(normalized, "joven", "jovenes", "jóvenes")) 
            return createLocalJSON("joven", "De poca edad. Persona en la juventud.");
        if (matches(normalized, "alto", "altos", "alta", "altas")) 
            return createLocalJSON("alto", "De gran altura. Elevado.");
        if (matches(normalized, "bajo", "bajos", "baja", "bajas")) 
            return createLocalJSON("bajo", "De poca altura. De nivel inferior.");
        if (matches(normalized, "rapido", "rápido", "rapidos", "rápidos", "rapida", "rápida", "rapidas", "rápidas")) 
            return createLocalJSON("rápido", "Que se mueve o actúa con velocidad.");
        if (matches(normalized, "lento", "lentos", "lenta", "lentas")) 
            return createLocalJSON("lento", "Que se mueve o actúa con poca velocidad.");
        if (matches(normalized, "facil", "fácil", "faciles", "fáciles")) 
            return createLocalJSON("fácil", "Que no requiere mucho esfuerzo. Sencillo.");
        if (matches(normalized, "dificil", "difícil", "dificiles", "difíciles")) 
            return createLocalJSON("difícil", "Que requiere mucho esfuerzo. Complicado.");
        if (matches(normalized, "feliz", "felices")) 
            return createLocalJSON("feliz", "Que siente alegría y satisfacción.");
        if (matches(normalized, "triste", "tristes")) 
            return createLocalJSON("triste", "Que siente pena o melancolía.");
        if (matches(normalized, "rico", "ricos", "rica", "ricas")) 
            return createLocalJSON("rico", "Que tiene abundancia de bienes. Sabroso.");
        if (matches(normalized, "pobre", "pobres")) 
            return createLocalJSON("pobre", "Que carece de recursos económicos. Escaso.");
        
        return null;
    }
    
    private static String normalizeWord(String word) {
        // Normalizar: quitar acentos y convertir a minúsculas
        return word.toLowerCase()
            .replace("á", "a").replace("é", "e").replace("í", "i")
            .replace("ó", "o").replace("ú", "u").replace("ñ", "n");
    }
    
    private static boolean matches(String normalized, String... variants) {
        for (String variant : variants) {
            if (normalized.equals(variant.toLowerCase()) || 
                normalized.equals(normalizeWord(variant))) {
                return true;
            }
        }
        return false;
    }
    
    private static String createLocalJSON(String word, String definition) {
        // Crear un JSON similar al formato de la API para que el parser funcione
        return "[" +
            "{" +
            "\"word\":\"" + word + "\"," +
            "\"meanings\":[" +
            "{" +
            "\"partOfSpeech\":\"sustantivo\"," +
            "\"definitions\":[" +
            "{" +
            "\"definition\":\"" + definition + "\"" +
            "}" +
            "]" +
            "}" +
            "]" +
            "}" +
            "]";
    }
}


