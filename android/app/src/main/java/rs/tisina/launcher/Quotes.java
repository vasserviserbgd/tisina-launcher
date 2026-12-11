package rs.tisina.launcher;

import java.util.Calendar;

/** Citat dana — spisak je u aplikaciji, ništa se ne preuzima sa interneta. */
final class Quotes {
    private Quotes() {}

    private static final String[][] Q = {
            {"Nije da imamo malo vremena, nego ga mnogo gubimo.", "Seneka"},
            {"Putovanje od hiljadu milja počinje jednim korakom.", "Lao Ce"},
            {"Mi smo ono što stalno činimo. Izvrsnost nije čin, već navika.", "Aristotel"},
            {"Sreća tvog života zavisi od kvaliteta tvojih misli.", "Marko Aurelije"},
            {"Ne trudi se da stvari idu kako ti želiš, već želi da idu kako idu — i biće ti dobro.", "Epiktet"},
            {"Znam da ništa ne znam.", "Sokrat"},
            {"Ništa nije stalno osim promene.", "Heraklit"},
            {"Ko druge poznaje, mudar je. Ko sebe poznaje, prosvetljen je.", "Lao Ce"},
            {"Nije važno koliko sporo ideš, sve dok ne staješ.", "Konfučije"},
            {"Sadašnjost je njihova; budućnost, za koju sam stvarno radio, pripada meni.", "Nikola Tesla"},
            {"Ako želiš da otkriješ tajne univerzuma, misli u terminima energije, frekvencije i vibracije.", "Nikola Tesla"},
            {"Mašta je važnija od znanja.", "Albert Ajnštajn"},
            {"Život je kao vožnja bicikla — da bi održao ravnotežu, moraš da se krećeš.", "Albert Ajnštajn"},
            {"Ne možeš dva puta ući u istu reku.", "Heraklit"},
            {"Bogat nije onaj ko ima mnogo, nego onaj kome malo treba.", "Seneka"},
            {"Dok odlažemo, život prolazi.", "Seneka"},
            {"Imaš moć nad svojim umom, ne nad spoljnim događajima. Shvati to i naći ćeš snagu.", "Marko Aurelije"},
            {"Najbolja osveta je ne biti kao onaj ko ti je naudio.", "Marko Aurelije"},
            {"Prvo reci sebi šta želiš da budeš, a onda radi ono što moraš.", "Epiktet"},
            {"Ne objašnjavaj svoju filozofiju. Živi je.", "Epiktet"},
            {"Ko hoće — nađe način; ko neće — nađe izgovor.", "narodna izreka"},
            {"Bolje vrabac u ruci nego golub na grani.", "narodna izreka"},
            {"Ko rano rani, dve sreće grabi.", "narodna izreka"},
            {"Strpljen — spašen.", "narodna izreka"},
            {"Kap po kap — eto mora.", "narodna izreka"},
            {"Ne ostavljaj za sutra ono što možeš uraditi danas.", "Bendžamin Frenklin"},
            {"Ulaganje u znanje donosi najbolju kamatu.", "Bendžamin Frenklin"},
            {"Dobro urađeno je bolje od dobro rečenog.", "Bendžamin Frenklin"},
            {"Nisam pogrešio, samo sam pronašao deset hiljada načina koji ne rade.", "Tomas Edison"},
            {"Genijalnost je jedan odsto inspiracije i devedeset devet odsto znoja.", "Tomas Edison"},
            {"Budi promena koju želiš da vidiš u svetu.", "Mahatma Gandi"},
            {"Snaga ne dolazi iz fizičke sposobnosti, već iz nesalomive volje.", "Mahatma Gandi"},
            {"Uči kao da ćeš živeti večno, živi kao da ćeš umreti sutra.", "Mahatma Gandi"},
            {"Ono što nas ne ubije, ojača nas.", "Fridrih Niče"},
            {"Ko ima zašto da živi, podneće gotovo svako kako.", "Fridrih Niče"},
            {"Jednostavnost je krajnja sofisticiranost.", "Leonardo da Vinči"},
            {"Gvožđe rđa kad se ne koristi; tako i um bez upotrebe slabi.", "Leonardo da Vinči"},
            {"Kad se jedna vrata sreće zatvore, otvore se druga.", "Helen Keler"},
            {"Sami možemo malo; zajedno možemo mnogo.", "Helen Keler"},
            {"Život se može razumeti unazad, ali se mora živeti unapred.", "Seren Kjerkegor"},
            {"Mislim, dakle postojim.", "Rene Dekart"},
            {"Strpljenje je gorko, ali je njegov plod sladak.", "Žan-Žak Ruso"},
            {"Svaki dan je nova prilika da promeniš svoj život.", "narodna mudrost"},
            {"Čovek je ono što misli ceo dan.", "Ralf Valdo Emerson"},
            {"Uradi ono čega se plašiš, i strah će sigurno nestati.", "Ralf Valdo Emerson"},
            {"Ono što leži iza nas i pred nama sitnica je prema onome što leži u nama.", "Ralf Valdo Emerson"},
            {"Idi pouzdano u pravcu svojih snova.", "Henri Dejvid Toro"},
            {"Bogatstvo je sposobnost da potpuno doživiš život.", "Henri Dejvid Toro"},
            {"Hrabrost nije odsustvo straha, već odluka da je nešto važnije od straha.", "Ambrouz Redmond"},
            {"Najteže je početi. Ostalo je samo istrajnost.", "Amelija Erhart"},
            {"Vreme je novac.", "Bendžamin Frenklin"},
            {"Pametan čovek ne govori sve što zna, ali zna sve što govori.", "Aristotel"},
            {"Obrazovanje ima gorko korenje, ali slatke plodove.", "Aristotel"},
            {"Gde ima volje, ima i puta.", "engleska izreka"},
            {"Mir dolazi iznutra. Ne traži ga spolja.", "Buda"},
            {"Ne zadržavaj se u prošlosti, ne sanjaj o budućnosti — usredsredi um na sadašnji trenutak.", "Buda"},
            {"Ljubaznost u rečima stvara poverenje.", "Lao Ce"},
            {"Priroda se ne žuri, a ipak sve stigne.", "Lao Ce"},
            {"Biraj posao koji voliš i nećeš morati da radiš nijedan dan u životu.", "Konfučije"},
            {"Naša najveća slava nije u tome da nikad ne padnemo, već da ustanemo svaki put kad padnemo.", "Konfučije"},
    };

    static int count() {
        return Q.length;
    }

    /** Indeks citata za današnji dan. */
    static int today() {
        Calendar c = Calendar.getInstance();
        return (c.get(Calendar.YEAR) * 366 + c.get(Calendar.DAY_OF_YEAR)) % Q.length;
    }

    static String text(int i) {
        return Q[((i % Q.length) + Q.length) % Q.length][0];
    }

    static String author(int i) {
        return Q[((i % Q.length) + Q.length) % Q.length][1];
    }
}
