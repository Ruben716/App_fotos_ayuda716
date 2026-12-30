package com.photomax.app.ui

class FakeChoiceStore : ChoiceStore {
    var saved = UserChoices()
        private set

    override fun load() = saved

    override fun save(choices: UserChoices) {
        saved = choices
    }
}
