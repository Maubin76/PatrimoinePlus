package fr.maubin.patrimoineplus.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.LocalDate
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

/*
	Conversions de types pour Room : une date est stockée en texte ISO
	(« 2026-10-07 »), ce qui garde le tri et les requêtes par intervalle.
*/
class Converters
{
	/*
		Date vers texte ISO.
		inDate : date
	*/
	@TypeConverter
	fun fromDate(inDate: LocalDate?): String? = inDate?.toString()

	/*
		Texte ISO vers date.
		inText : texte ISO
	*/
	@TypeConverter
	fun toDate(inText: String?): LocalDate? = inText?.let(LocalDate::parse)
}

/*
	Base locale de l'application, seule source de données. Le schéma de chaque
	version est exporté dans app/schemas ; toute évolution passe par une
	migration, pour ne jamais perdre de données.
	Version 2 : symbole de cotation des actifs (colonne ajoutée, migration automatique).
	Version 3 : opération liée (vente d'un bien → son achat ; colonne ajoutée, migration automatique).
	Version 4 : opérations récurrentes et crédits (tables ajoutées, migration automatique).
	Version 5 : bien financé par un crédit (colonne ajoutée, migration automatique).
	Version 6 : profils et propriétaires des comptes (table et colonne ajoutées,
	migration automatique ; base d'avant : un profil « Moi » à la lecture).
	Version 7 : thèmes de couleurs personnalisés (table ajoutée, migration automatique).
	Version 8 : budget et objectifs du PC gardés (table ajoutée, migration automatique).
	Version 9 : ordre alphabétique par défaut (schéma inchangé ; les ordres des
	comptes et des catégories sont remis à zéro, voir AlphabeticalOrder).
	Version 10 : section choisie d'une opération récurrente (colonne ajoutée,
	migration automatique).
*/
@Database(
	entities     = [
		AccountEntity::class,
		CategoryEntity::class,
		AssetEntity::class,
		TransactionEntity::class,
		PostingEntity::class,
		TradeEntity::class,
		AccountStatementEntity::class,
		AssetPriceEntity::class,
		RecurrenceEntity::class,
		LoanEntity::class,
		ProfileEntity::class,
		ThemeEntity::class,
		PlanEntity::class
	],
	version       = 10,
	exportSchema  = true,
	autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9, spec = AlphabeticalOrder::class), AutoMigration(from = 9, to = 10)]
)
@TypeConverters(Converters::class)
abstract class PatrimoineDatabase : RoomDatabase()
{
	// Accès aux comptes.
	abstract fun accountDao(): AccountDao

	// Accès aux catégories.
	abstract fun categoryDao(): CategoryDao

	// Accès aux opérations.
	abstract fun transactionDao(): TransactionDao

	// Accès aux actifs et aux cours.
	abstract fun assetDao(): AssetDao

	// Accès aux relevés.
	abstract fun statementDao(): StatementDao

	// Accès aux opérations récurrentes et aux crédits.
	abstract fun planningDao(): PlanningDao

	// Accès en bloc pour l'export et l'import.
	abstract fun backupDao(): BackupDao

	companion object
	{
		const val kFileName = "patrimoine.db"									// fichier de la base
	}
}

/*
	Passage à la version 9 : comptes et catégories rangés par nom, comme le
	PC le fait en relisant un fichier d'avant le format 11 (ordres remis à
	zéro ; une réorganisation à la main redonne des ordres non nuls).
*/
class AlphabeticalOrder : AutoMigrationSpec
{
	/*
		Remet les ordres à zéro après la migration.
		inDb : base migrée
	*/
	override fun onPostMigrate(inDb: SupportSQLiteDatabase)
	{
		inDb.execSQL("UPDATE account SET sortOrder = 0")
		inDb.execSQL("UPDATE category SET sortOrder = 0")
	}
}
