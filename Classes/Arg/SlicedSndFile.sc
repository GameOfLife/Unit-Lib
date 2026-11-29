UDataBuf : BufSndFile {

	classvar <globalData;
	var <name;
	var <bufid;

	*initClass {
		globalData = ();
		globalClassKeyDict.put( \d, this );
	}

	*makeBufID { ^Date.localtime.hash }

	*new { |data, name = \data, id|
		^super.newCopyArgs.init( data, name, id );
	}

	init { |inData, inName, inID|
		this.bufid = inID;
		this.name = inName;
		this.data = inData;
	}

	id {
		^[
			this.class.globalKey,
			this.name,
			this.bufid,
		].join( $_ ).asSymbol
	}


	*prFromID { |id|
		var splitID, name, bufid;
		splitID = id.asString.split($_)[1..];
		bufid = splitID.last.interpret;
		splitID.pop;
		name = splitID.join( $_ ).asSymbol;
		^this.new( globalData[ id ], name, bufid );
	}

	bufid_ { |newBufID|
		bufid = newBufID ?? { this.class.makeBufID; };
		this.changed( \bufid, bufid );
	}

	name_ { |newName|
		name = newName ? \data;
		this.changed( \name, name );
	}

	makeUnique {
		var data;
		data = this.data.copy;
		this.bufid = this.class.makeBufID;
		this.data = data;
	}

	data { ^globalData[ this.id ] }

	dataForBuf { ^this.data.as( FloatArray ) }

	data_ { |newData|
		globalData[ this.id ] = newData;
		this.class.changed( \globalData, this.id, newData );
	}

	at { |index| ^this.data[ index ] }
	put { |index, value|
		this.data.put( index, value );
		this.class.changed( \globalData, this.id, this.data );
	}

	asControlInputFor { |server, startPos = 0|
		^this.findGlobal( server ) ?? { this.currentBuffer(server, startPos) };
	}

	// not used by Unit:
	asControlInput {
		^this.asControlInputFor( Server.default ); // assume default server
	}

	makeBuffer { |server, startPos = 0, action, bufnum, add = true|
		var buf;
		buf = Buffer.uSendCollection( server, this.dataForBuf, 1, -1, action: action );
		if( add ) { this.addBuffer( buf ); };
		^buf;
	}

	updateBuffers { |action|
		var buffers, data;
		buffers = this.getAllBuffers;
		if( buffers.size > 0 ) {
			data = this.dataForBuf;
			action = MultiActionFunc( action );
			buffers.do({ |buf|
				buf.uAdjustNumFrames( data.size, {
					{ buf.sendCollection( data, 0, -1, action.getAction ); }.fork;
				});
			});
		} {
			action.value(this);
		};
	}

	u_waitTime { ^1 }

	printOn { arg stream;
		stream << this.class.name << "(" <<* [
			this.data, name
		]  << ")"
	}

	storeOn { arg stream;
		stream << this.class.name << "(" <<* [ // use newBasic to prevent file reading
			this.data, name, this.bufid
		]  << ")" <<
		if( this.hasGlobal == true ) { ".hasGlobal_(true)" } { "" };
	}

}

UWaveTableBuf : UDataBuf {

	*initClass {
		globalClassKeyDict.put( \wt, this );
	}

	dataForBuf { ^this.data.as(Signal).asWavetable }

}

USndFileSliceBuf : UDataBuf {

	var <>sfNumFrames;

	*initClass {
		globalClassKeyDict.put( \ssl, this );
	}

	*new { |data, bufSndFile, id|
		var name, sfNumFrames;
		name = bufSndFile !? _.path !? _.basename ? 'untitled';
		sfNumFrames =  bufSndFile !? _.numFrames;
		^super.new( data, name, id ).sfNumFrames_( sfNumFrames );
	}

	slices { ^this.data[0,2..] }
	slices_ { |newSlices, keepDurs = false|
		if( keepDurs ) {
			this.data = [
				newSlices,
				this.sliceDurs.wrapExtend( newSlices.size )
			].flop.flat
		} {
			this.data = [
				newSlices,
				(newSlices ++ [ sfNumFrames ? -1 ]).differentiate[1..]
			].flop.flat
		};
	}

	sliceDurs { ^this.data[1,3..] }
	sliceDurs_ { |newDurs|
		if( newDurs.notNil ) {
			this.data = this.slices.collect({ |item, i|
				[ item, newDurs.wrapAt( i ) ]
			}).flat;
		} {
			this.data = [
				this.slices,
				(this.slices ++ [ sfNumFrames ? -1 ]).differentiate[1..]
			].flop.flat
		}
	}

}

SlicedBufSndFile : BufSndFile {

	var <sliceBuf;
	var <>bufSndFiles;

	*initClass {
		globalClassKeyDict.put( \ssf, this );
	}

	slices_ { |newSlices|
		if( sliceBuf.isNil ) {
			sliceBuf = USndFileSliceBuf( nil, this )
			.slices_( newSlices )
			.hasGlobal_( this.hasGlobal );
		} {
			sliceBuf.slices = newSlices;
		};
		this.changed( \slices, newSlices );
	}

	slices { ^sliceBuf !? _.slices ? nil }

	makeBuffer { |server, startPos = 0, action, bufnum, add = true|
		action = MultiActionFunc( action );
		sliceBuf !? { |sb|
			if( sb.hasGlobal.not ) {
				sb.makeBuffer( server, startPos, action.getAction, bufnum, add )
			};
		};
		^super.makeBuffer( server, startPos, action.getAction, bufnum, add );
	}

	freeBufferFor { |server|
		sliceBuf !? { sliceBuf.freeBufferFor( server ) };
		super.freeBufferFor( server );
	}

	freeAllBuffers { |server|
		sliceBuf !? { sliceBuf.freeAllBuffers( server ) };
		super.freeAllBuffers( server );
	}

	hasGlobal_ { |bool|
		sliceBuf !? { sliceBuf.hasGlobal_( bool ) };
		super.hasGlobal_( bool );
	}

	asControlInputFor { |server, startPos = 0| // bufnum, rate, sliceBuf or -1
		^[
			this.findGlobal( server ) ?? { this.currentBuffer(server, startPos) },
			rate, this.sliceBuf !? _.asControlInputFor( server, startPos ) ? -1
		]
	}

	// not used by Unit:
	asControlInput {
		^this.asControlInputFor( Server.default ); // assume default server
	}

	storeOn { arg stream;
		stream << this.class.name << ".newBasic(" <<* [ // use newBasic to prevent file reading
		    path.formatGPath.quote, numFrames, numChannels, sampleRate,
             startFrame, endFrame, rate
		]  << ")" <<
		if( this.useChannels.notNil ) { ".useChannels_(%)".format( useChannels ) } { "" } <<
		if( sliceBuf.notNil ) { ".slices_(%)".format( sliceBuf.slices.cs ) } { "" } <<
		if( this.hasGlobal == true ) { ".hasGlobal_(true)" } { "" };
	}

	makeBufSndFile { |index = 0|
		var start, end;
		start = (this.slices ?? {[]})[index] ? 0;
		end = (this.slices ?? {[]})[index+1] ?? { this.numFrames; };
		^BufSndFile.newBasic( path.formatGPath, numFrames, numChannels, sampleRate, start, end, rate, loop )
		.useChannels_( useChannels )
	}

	asBufSndFile { ^this.as( BufSndFile ) }

	fillBufSndFiles {
		bufSndFiles = this.slices.collect({ |slice,i| this.makeBufSndFile( i ); });
	}
}