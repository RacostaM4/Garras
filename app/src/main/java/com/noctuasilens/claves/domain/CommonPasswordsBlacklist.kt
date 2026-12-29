package com.noctuasilens.claves.domain

import java.util.Locale

/**
 * Compact offline blacklist of the most breached and predictable passwords (300+ entries).
 * Pure JVM, zero network API calls.
 */
object CommonPasswordsBlacklist {

    private val PASSWORDS: Set<String> = hashSetOf(
        "123456", "1234567", "12345678", "123456789", "1234567890", "12345", "1234",
        "123", "123123", "123321", "111111", "11111111", "000000", "00000000", "222222",
        "333333", "444444", "555555", "666666", "777777", "7777777", "888888", "88888888",
        "999999", "987654321", "987654", "654321", "54321", "112233", "121212", "131313",
        "102030", "111222", "123654", "147258", "147258369", "159753", "1q2w3e", "1q2w3e4r",
        "1q2w3e4r5t", "1qaz2wsx", "q1w2e3r4", "q1w2e3r4t5", "qwerty", "qwerty1", "qwerty12",
        "qwerty123", "qwertyuiop", "qwertz", "azerty", "asdfgh", "asdfghjkl", "asdf1234",
        "zxcvbn", "zxcvbnm", "zxcv1234", "password", "password1", "password12", "password123",
        "password!", "password01", "passw0rd", "p@ssword", "p@ssw0rd", "pass123", "pass1234",
        "pass", "passwd", "passcode", "letmein", "letmein1", "welcome", "welcome1", "welcome123",
        "admin", "admin1", "admin123", "admin1234", "administrator", "root", "toor", "user",
        "guest", "default", "changeme", "master", "login", "access", "secret", "test", "test123",
        "testing", "demo", "sample", "temp", "temp123", "nopassword", "unknown", "none",
        "abc123", "abcd1234", "abcdef", "abcdefg", "abcdefgh", "a1b2c3", "a1b2c3d4", "aa123456",
        "iloveyou", "iloveyou1", "loveyou", "love123", "lovely", "sunshine", "princess",
        "monkey", "monkey123", "dragon", "dragon123", "shadow", "superman", "batman", "spiderman",
        "pokemon", "starwars", "harrypotter", "naruto", "goku", "matrix", "hacker", "ninja",
        "football", "baseball", "basketball", "soccer", "hockey", "tennis", "golfer", "chelsea",
        "arsenal", "liverpool", "barcelona", "realmadrid", "messi", "ronaldo", "jordan", "michael",
        "jennifer", "jessica", "ashley", "daniel", "matthew", "andrew", "joshua", "anthony",
        "robert", "william", "charlie", "thomas", "george", "michelle", "amanda", "nicole",
        "melissa", "sarah", "hannah", "laura", "carlos", "miguel", "javier", "alejandro",
        "fernando", "roberto", "ricardo", "manuel", "joseph", "martin", "david", "maria",
        "carmen", "andrea", "diana", "sofia", "valeria", "camila", "natalia", "monica",
        "paola", "gabriela", "patricia", "elizabeth", "samantha", "victoria", "rachel", "heather",
        "summer", "winter", "spring", "autumn", "flower", "butter", "butterfly", "pepper",
        "ginger", "coffee", "chocolate", "cookie", "banana", "orange", "purple", "yellow",
        "silver", "golden", "freedom", "forever", "friends", "family", "heaven", "angel",
        "angles", "thunder", "lightning", "buster", "ranger", "hunter", "killer", "sniper",
        "corvette", "ferrari", "mustang", "camaro", "toyota", "nissan", "yamaha", "harley",
        "computer", "internet", "google", "facebook", "twitter", "amazon", "apple", "samsung",
        "iphone", "android", "windows", "linux", "ubuntu", "cisco", "oracle", "server",
        "security", "firewall", "network", "system", "database", "backup", "money", "dollar",
        "banking", "bitcoin", "crypto", "wallet", "mexico", "mexico123", "mexicano", "guadalajara",
        "monterrey", "cancun", "espana", "madrid", "colombia", "bogota", "argentina", "buenosaires",
        "chile", "santiago", "peru", "lima", "america", "london", "paris", "tokyo", "berlin",
        "contrasena", "contraseña", "contrasenia", "clave", "clave123", "clave1234", "miclave",
        "seguridad", "acceso", "usuario", "correo", "sistema", "familia", "teamo", "teamo123",
        "amorcito", "princesa", "estrella", "corazon", "hola", "hola123", "hola1234", "buenosdias",
        "campeon", "tigre", "tigres", "aguilas", "chivas", "pumas", "america123", "futbol",
        "perro", "gato", "conejo", "oso", "lobo", "leon", "toro", "cielo", "luna", "sol",
        "tierra", "fuego", "agua", "viento", "musica", "guitarra", "piano", "fiesta", "playa",
        "verano", "invierno", "primavera", "otono", "enero", "febrero", "marzo", "abril",
        "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
        "january", "february", "march", "april", "june", "july", "august", "september",
        "october", "november", "december", "monday", "friday", "sunday", "holiday", "vacation",
        "birthday", "happy", "smile", "lucky", "star", "dream", "magic", "power", "energy",
        "sparky", "tigger", "snoopy", "scooter", "peanut", "muffin", "dakota", "chester",
        "maggie", "bailey", "buddy", "molly", "bella", "max", "jack", "rocky", "bear", "duke",
        "puppy", "kitten", "kitty", "horse", "monkey1", "trustno1", "starlight", "midnight",
        "sunlight", "moonlight", "rainbow", "phoenix", "falcon", "eagle", "tiger", "panther",
        "wolves", "wizard", "knight", "castle", "kingdom", "silver1", "diamond", "emerald",
        "sapphire", "platinum", "titanium", "zombie", "vampire", "ghost", "spirit", "galaxy",
        "rocket", "planet", "cosmos", "thunder1", "storm", "blizzard", "tornado", "hurricane",
        "volcano", "avalanche", "cyber", "alpha", "beta", "gamma", "delta", "omega", "sigma",
        "matrix1", "vector", "nexus", "fusion", "quantum", "photon", "neutron", "proton",
        "p@ss1234", "qwerty!", "abc12345", "1234abcd", "asdf123", "zxc123", "0123456789"
    )

    val size: Int
        get() = PASSWORDS.size

    fun contains(password: String): Boolean {
        if (password.isEmpty()) return false
        return password.lowercase(Locale.US) in PASSWORDS
    }
}
