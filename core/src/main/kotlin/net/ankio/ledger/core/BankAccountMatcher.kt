package net.ankio.ledger.core

object BankAccountMatcher {
    data class Account(val uid:String,val name:String,val description:String,val kind:String)
    fun match(bank:BankMessages.Bank,tail:String?,accounts:List<Account>):String? {
        if(tail==null)return null
        return accounts.filter { account->
            val text=normalize(account.name+" "+account.description)
            val hasBank=account.kind==bank.accountKind && bank.accountKind!="bank" || bank.aliases.any(text::contains)
            val otherBank=BankMessages.banks.any { it.id!=bank.id && (text.contains(it.name) || it.accountKind!="bank" && it.accountKind==account.kind) }
            val tailNumbers=Regex("(?<![0-9])[0-9]{4}(?![0-9])").findAll(text).map { it.value }.toSet()
            (account.kind=="bank" || account.kind.startsWith("bank_")) && hasBank && !otherBank && tailNumbers==setOf(tail)
        }.singleOrNull()?.uid
    }
}
