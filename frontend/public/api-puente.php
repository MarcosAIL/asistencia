<?php
// Puente /api -> backend Spring Boot (127.0.0.1:8080).
// En hosting compartido Apache no permite reenviar desde .htaccess ([P]); este archivo hace ese
// trabajo: recibe cada petición /api/..., la pasa al backend y devuelve su respuesta tal cual.

$BACKEND = 'http://127.0.0.1:8080';

$uri = $_SERVER['REQUEST_URI'] ?? '';
if (strpos($uri, '/api/') !== 0) {
    http_response_code(404);
    exit;
}

function responderError($codigo, $mensaje) {
    http_response_code($codigo);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['message' => $mensaje], JSON_UNESCAPED_UNICODE);
    exit;
}

if (!function_exists('curl_init')) {
    responderError(500, 'El hosting no tiene activada la extensión cURL de PHP.');
}

// Cabeceras que se pasan al backend
$entrantes = function_exists('getallheaders') ? array_change_key_case(getallheaders(), CASE_LOWER) : [];
$autorizacion = $entrantes['authorization']
    ?? $_SERVER['HTTP_AUTHORIZATION']
    ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION']
    ?? '';
$cabeceras = ['Expect:']; // evita el "100 Continue" en subidas
if ($autorizacion !== '') $cabeceras[] = 'Authorization: ' . $autorizacion;
// Origin y las cabeceras de consulta CORS: sin ellas el backend no responde los permisos que necesita el APK
// (la app del celular corre en https://localhost y llama a este dominio).
// En cambio, la web de este mismo dominio NO es CORS: si se le pasara su Origin, el backend la rechazaría
// ("Invalid CORS request") porque solo admite el origen del APK. Por eso solo se pasa un Origin ajeno.
$origen = $entrantes['origin'] ?? '';
$propio = 'https://' . ($_SERVER['HTTP_HOST'] ?? '');
if ($origen !== '' && strcasecmp(rtrim($origen, '/'), $propio) !== 0) {
    $cabeceras[] = 'Origin: ' . $origen;
    foreach (['access-control-request-method' => 'Access-Control-Request-Method',
              'access-control-request-headers' => 'Access-Control-Request-Headers'] as $k => $nombre) {
        if (!empty($entrantes[$k])) $cabeceras[] = $nombre . ': ' . $entrantes[$k];
    }
}
foreach (['accept' => 'Accept', 'accept-language' => 'Accept-Language', 'user-agent' => 'User-Agent'] as $k => $nombre) {
    if (!empty($entrantes[$k])) $cabeceras[] = $nombre . ': ' . $entrantes[$k];
}
// IP real del cliente (reemplaza, no agrega: nadie puede falsificarla) y protocolo
$cabeceras[] = 'X-Forwarded-For: ' . ($_SERVER['REMOTE_ADDR'] ?? '');
$cabeceras[] = 'X-Forwarded-Proto: https';

$ch = curl_init($BACKEND . $uri);
$metodo = $_SERVER['REQUEST_METHOD'] ?? 'GET';
curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $metodo);

// Cuerpo de la petición
$tipo = $_SERVER['CONTENT_TYPE'] ?? '';
if (stripos($tipo, 'multipart/form-data') === 0) {
    // PHP ya separó los archivos subidos (Excel de personal, PDF de sustento): se vuelven a armar
    $campos = $_POST;
    foreach ($_FILES as $campo => $archivo) {
        if (is_array($archivo['name'])) continue;
        if ($archivo['error'] === UPLOAD_ERR_INI_SIZE || $archivo['error'] === UPLOAD_ERR_FORM_SIZE) {
            responderError(413, 'El archivo es más grande de lo que permite el hosting (' . ini_get('upload_max_filesize') . ').');
        }
        if ($archivo['error'] !== UPLOAD_ERR_OK) {
            responderError(400, 'No se pudo recibir el archivo. Inténtalo de nuevo.');
        }
        $campos[$campo] = new CURLFile($archivo['tmp_name'], $archivo['type'], $archivo['name']);
    }
    curl_setopt($ch, CURLOPT_POSTFIELDS, $campos);
} else {
    $cuerpo = file_get_contents('php://input');
    if ($cuerpo !== '' && $cuerpo !== false) {
        curl_setopt($ch, CURLOPT_POSTFIELDS, $cuerpo);
    }
    if ($tipo !== '') $cabeceras[] = 'Content-Type: ' . $tipo;
}

// Cabeceras de la respuesta que se devuelven al navegador
$devolver = ['content-type', 'content-disposition', 'cache-control', 'vary',
    'access-control-allow-origin', 'access-control-allow-methods', 'access-control-allow-headers',
    'access-control-allow-credentials', 'access-control-expose-headers', 'access-control-max-age'];
$cabecerasRespuesta = [];
curl_setopt($ch, CURLOPT_HEADERFUNCTION, function ($ch, $linea) use (&$cabecerasRespuesta, $devolver) {
    if (stripos($linea, 'HTTP/') === 0) {
        $cabecerasRespuesta = []; // nueva respuesta (por ejemplo tras un 100 Continue)
    } else {
        $partes = explode(':', $linea, 2);
        if (count($partes) === 2 && in_array(strtolower(trim($partes[0])), $devolver, true)) {
            $cabecerasRespuesta[] = trim($linea);
        }
    }
    return strlen($linea);
});

curl_setopt_array($ch, [
    CURLOPT_HTTPHEADER => $cabeceras,
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_CONNECTTIMEOUT => 10,
    CURLOPT_TIMEOUT => 180, // la importación de 200 trabajadores puede tardar
    CURLOPT_FOLLOWLOCATION => false,
]);

$respuesta = curl_exec($ch);
if ($respuesta === false) {
    responderError(502, 'El servidor de la aplicación no responde. Intenta de nuevo en un minuto.');
}
$codigo = curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
curl_close($ch);

http_response_code($codigo);
foreach ($cabecerasRespuesta as $h) {
    header($h);
}
echo $respuesta;
