+ Window {
	// hack to put a window realy in the front
	uFront { this.visible_(false).visible_(true).front }
}

+ View {
	// hack to put a window realy in the front
	uFront { this.findWindow.visible_(false).visible_(true).front }
}
