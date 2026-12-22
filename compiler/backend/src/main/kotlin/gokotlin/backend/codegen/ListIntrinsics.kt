package gokotlin.backend.codegen

/**
 * Operations on Kotlin list objects. Helpers that only read a slice are
 * handled at the argument boundary. Mutations always target the object.
 */
internal object ListIntrinsics {
    fun member(name:String,arity:Int):IntrinsicSpec? {
        val code=when(name) {
            "<get-size>" -> "\$0.Len()"
            "isEmpty" -> "\$0.Len() == 0"
            "get" -> "\$0.Get(\$1)"
            "indexOf" -> "\$0.IndexOf(\$1)"
            "lastIndexOf" -> "\$0.LastIndexOf(\$1)"
            "contains" -> "\$0.Contains(\$1)"
            "add" -> if(arity==3) "\$0.Insert(\$1,\$2)" else "\$0.Add(\$1)"
            "addAll" -> if(arity==3) "\$0.InsertAll(\$1,\$2)" else "\$0.AddAll(\$1)"
            "appendArray" -> "\$0.AddAll(\$1)"
            "remove" -> "\$0.Remove(\$1)"
            "removeAt" -> "\$0.RemoveAt(\$1)"
            "set" -> "\$0.Set(\$1,\$2)"
            "clear" -> "\$0.Clear()"
            "ensureCapacity" -> "\$0.Grow(\$1)"
            "trimToSize" -> "\$0.Trim()"
            "sortStableInPlace" -> "\$0.SortBy(\$1)"
            "sortStableInPlaceWith","sortWith" -> "\$0.SortBy(\$1.Compare)"
            "sort" -> "\$0.Sort()"
            "asSequence" -> "\$0.All()"
            "subList" -> "\$0.SubList(\$1,\$2)"
            "asReversed" -> "\$0.AsReversed()"
            else -> return null
        }
        return IntrinsicSpec(code,null)
    }
}
